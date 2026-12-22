package co.tumipay.payin.application.command.custodyevent;

import co.tumipay.payin.application.command.custodyevent.CustodyEventInbox.ClaimedEvent;
import co.tumipay.payin.application.command.custodyevent.ProcessedCustodyEvent.Outcome;
import co.tumipay.payin.application.shared.BackoffPolicy;
import co.tumipay.payin.application.shared.CommandHandler;
import co.tumipay.payin.application.shared.TransactionRunner;
import co.tumipay.payin.domain.asset.AssetNetwork;
import co.tumipay.payin.domain.asset.AssetNetworkRepository;
import co.tumipay.payin.domain.custody.CustodyEvent;
import co.tumipay.payin.domain.custody.CustodyEventType;
import co.tumipay.payin.domain.ledger.JournalEntry;
import co.tumipay.payin.domain.ledger.LedgerRepository;
import co.tumipay.payin.domain.onchain.OnChainTransfer;
import co.tumipay.payin.domain.onchain.TransferObservation;
import co.tumipay.payin.domain.payin.PayinOrder;
import co.tumipay.payin.domain.payin.PayinOrderRepository;
import co.tumipay.payin.domain.payin.PayinStatus;
import co.tumipay.payin.domain.payin.ReorgOutcome;
import co.tumipay.payin.domain.shared.DomainException;
import co.tumipay.payin.domain.shared.ErrorCode;
import co.tumipay.payin.domain.shared.InvalidValueException;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/**
 * El estado de la orden, el asiento y la marca del evento se confirman en una sola transacción:
 * o queda todo, o el evento sigue pendiente.
 */
public final class ProcessCustodyEventHandler
        implements CommandHandler<ProcessCustodyEventCommand, Optional<ProcessedCustodyEvent>> {

    private final CustodyEventInbox inbox;
    private final PayinOrderRepository orders;
    private final AssetNetworkRepository assetNetworks;
    private final LedgerRepository ledger;
    private final TransactionRunner transactions;
    private final BackoffPolicy backoff;
    private final Clock clock;

    public ProcessCustodyEventHandler(
            CustodyEventInbox inbox, PayinOrderRepository orders, AssetNetworkRepository assetNetworks,
            LedgerRepository ledger, TransactionRunner transactions, BackoffPolicy backoff, Clock clock) {
        this.inbox = inbox;
        this.orders = orders;
        this.assetNetworks = assetNetworks;
        this.ledger = ledger;
        this.transactions = transactions;
        this.backoff = backoff;
        this.clock = clock;
    }

    @Override
    public Class<ProcessCustodyEventCommand> commandType() {
        return ProcessCustodyEventCommand.class;
    }

    @Override
    public Optional<ProcessedCustodyEvent> handle(ProcessCustodyEventCommand command) {
        AtomicReference<ClaimedEvent> current = new AtomicReference<>();
        try {
            return transactions.inTransaction(() -> {
                Optional<ClaimedEvent> claimed = inbox.claimNext(clock.instant());
                claimed.ifPresent(current::set);
                return claimed.map(event -> apply(event, clock.instant()));
            });
        } catch (RuntimeException e) {
            if (current.get() == null) {
                throw e;
            }
            return Optional.of(recover(current.get(), e));
        }
    }

    private ProcessedCustodyEvent apply(ClaimedEvent claimed, Instant now) {
        CustodyEvent event = claimed.event();
        Optional<AssetNetwork> assetNetwork = assetNetworks.findByReference(event.network(), event.assetReference());
        if (assetNetwork.isEmpty()) {
            return unmatched(claimed, "Unknown asset or network", now);
        }
        TransferObservation observation = toObservation(event, assetNetwork.get());
        Optional<PayinOrder> found = orders.findByDepositAddress(event.network(), observation.to())
                .filter(order -> order.details().assetNetwork().equals(assetNetwork.get().key()));
        if (found.isEmpty()) {
            return unmatched(claimed, "No order expects this asset at the destination address", now);
        }

        PayinOrder order = found.get();
        if (event.type() == CustodyEventType.TRANSFER_REORGED) {
            revert(order, observation, now);
        } else {
            observe(order, observation, now);
        }
        inbox.markProcessed(claimed, order.id(), now);
        return ProcessedCustodyEvent.of(claimed, order.id(), Outcome.APPLIED, order.status().name());
    }

    private void observe(PayinOrder order, TransferObservation observation, Instant now) {
        order.observeTransfer(observation, now);
        if (order.status() != PayinStatus.CONFIRMED) {
            orders.update(order);
            return;
        }
        OnChainTransfer payment = order.settle(now);
        orders.update(order);
        ledger.append(JournalEntry.settlement(order, payment, now));
    }

    private void revert(PayinOrder order, TransferObservation observation, Instant now) {
        ReorgOutcome outcome = order.revertTransfer(observation, now);
        orders.update(order);
        if (outcome == ReorgOutcome.REVERSAL_REQUIRED) {
            JournalEntry settlement = ledger.findSettlement(order.id())
                    .orElseThrow(() -> new IllegalStateException("A settled order must have a settlement entry"));
            ledger.append(settlement.reverse(now));
        }
    }

    private static TransferObservation toObservation(CustodyEvent event, AssetNetwork assetNetwork) {
        return new TransferObservation(
                event.transfer(),
                assetNetwork.addressFormat().parse("from_address", event.fromAddress()),
                assetNetwork.addressFormat().parse("to_address", event.toAddress()),
                event.amount(), event.blockNumber(), event.confirmations(), event.occurredAt());
    }

    private ProcessedCustodyEvent unmatched(ClaimedEvent claimed, String reason, Instant now) {
        inbox.markUnmatched(claimed, reason, now);
        return ProcessedCustodyEvent.of(claimed, null, Outcome.UNMATCHED, reason);
    }

    /** La transacción del intento ya se revirtió, así que el resultado se guarda en otra. */
    private ProcessedCustodyEvent recover(ClaimedEvent claimed, RuntimeException error) {
        if (error instanceof DomainException domain && domain.code() == ErrorCode.CONCURRENT_MODIFICATION) {
            return ProcessedCustodyEvent.of(claimed, null, Outcome.CONTENDED, null);
        }
        String detail = error.getClass().getSimpleName() + ": " + error.getMessage();
        int attempts = claimed.attempts() + 1;
        boolean permanent = error instanceof InvalidValueException;
        boolean failed = permanent || backoff.isExhausted(attempts);
        Instant now = clock.instant();
        transactions.inTransaction(() -> {
            if (failed) {
                inbox.markFailed(claimed, detail, now);
            } else {
                inbox.scheduleRetry(claimed, detail, now.plus(backoff.delayAfter(attempts)));
            }
            return null;
        });
        return ProcessedCustodyEvent.of(claimed, null, failed ? Outcome.FAILED : Outcome.RETRY_SCHEDULED, detail);
    }
}
