package co.tumipay.payin.application.command.custodyevent;

import co.tumipay.payin.application.command.custodyevent.ProcessedCustodyEvent.Outcome;
import co.tumipay.payin.application.command.custodyevent.port.CustodyEventInbox;
import co.tumipay.payin.application.command.custodyevent.port.CustodyEventInbox.ClaimedEvent;
import co.tumipay.payin.application.shared.BackoffPolicy;
import co.tumipay.payin.application.shared.CommandHandler;
import co.tumipay.payin.application.shared.TransactionRunner;
import co.tumipay.payin.domain.asset.model.AssetNetwork;
import co.tumipay.payin.domain.asset.port.AssetNetworkRepository;
import co.tumipay.payin.domain.custody.model.CustodyEvent;
import co.tumipay.payin.domain.ledger.model.JournalEntry;
import co.tumipay.payin.domain.ledger.port.LedgerRepository;
import co.tumipay.payin.domain.onchain.model.OnChainTransfer;
import co.tumipay.payin.domain.onchain.model.TransferObservation;
import co.tumipay.payin.domain.payin.enums.PayinStatus;
import co.tumipay.payin.domain.payin.enums.ReorgOutcome;
import co.tumipay.payin.domain.payin.exception.ConcurrentPayinChangeException;
import co.tumipay.payin.domain.payin.model.PayinOrder;
import co.tumipay.payin.domain.payin.port.PayinOrderRepository;
import co.tumipay.payin.domain.shared.exception.InvalidValueException;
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
                Optional<ClaimedEvent> claimed = inbox.claim(command.eventId());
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
        return assetNetworks.findByReference(event.network(), event.assetReference())
                .map(assetNetwork -> apply(claimed, assetNetwork, now))
                .orElseGet(() -> unmatched(claimed, "Unknown asset or network", now));
    }

    private ProcessedCustodyEvent apply(ClaimedEvent claimed, AssetNetwork assetNetwork, Instant now) {
        TransferObservation observation = toObservation(claimed.event(), assetNetwork);
        return orders.findByDepositAddress(assetNetwork.key().network(), observation.to())
                .filter(order -> order.details().assetNetwork().equals(assetNetwork.key()))
                .map(order -> apply(claimed, order, observation, now))
                .orElseGet(() -> unmatched(
                        claimed, "No order expects this asset at the destination address", now));
    }

    private ProcessedCustodyEvent apply(
            ClaimedEvent claimed, PayinOrder order, TransferObservation observation, Instant now) {
        switch (claimed.event().type()) {
            case TRANSFER_DETECTED, CONFIRMATIONS_UPDATED -> observe(order, observation, now);
            case TRANSFER_REORGED -> revert(order, observation, now);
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
        if (error instanceof ConcurrentPayinChangeException) {
            transactions.inTransaction(() -> {
                inbox.release(claimed, clock.instant());
                return null;
            });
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
