package co.tumipay.payin.domain.payin.model;

import co.tumipay.payin.domain.custody.model.DepositAddress;
import co.tumipay.payin.domain.onchain.model.OnChainTransfer;
import co.tumipay.payin.domain.onchain.model.TransferKey;
import co.tumipay.payin.domain.onchain.model.TransferObservation;
import co.tumipay.payin.domain.payin.enums.PayinStatus;
import co.tumipay.payin.domain.payin.enums.ReorgOutcome;
import co.tumipay.payin.domain.payin.enums.StatusReason;
import co.tumipay.payin.domain.payin.exception.InvalidTransitionException;
import co.tumipay.payin.domain.shared.Check;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Agregado raíz y límite de consistencia: contiene sus transferencias, de modo que todos los eventos
 * de una orden compiten por la misma versión.
 */
public final class PayinOrder {

    private final PayinDetails details;
    private final List<OnChainTransfer> transfers;
    private final List<StatusChange> pendingChanges = new ArrayList<>();
    private final long version;
    private PayinStatus status;
    private StatusReason statusReason;
    private DepositAddress depositAddress;

    private PayinOrder(
            PayinDetails details, PayinStatus status, StatusReason statusReason,
            DepositAddress depositAddress, List<OnChainTransfer> transfers, long version) {
        this.details = Check.required("details", details);
        this.status = status;
        this.statusReason = statusReason;
        this.depositAddress = depositAddress;
        this.transfers = new ArrayList<>(transfers);
        this.version = version;
    }

    public static PayinOrder create(PayinDetails details) {
        PayinOrder order = new PayinOrder(details, PayinStatus.CREATED, null, null, List.of(), 0);
        order.pendingChanges.add(new StatusChange(null, PayinStatus.CREATED, null, null, details.createdAt()));
        return order;
    }

    /** Reconstruye una orden guardada. No genera cambios de estado. */
    public static PayinOrder restore(
            PayinDetails details, PayinStatus status, StatusReason statusReason,
            DepositAddress depositAddress, List<OnChainTransfer> transfers, long version) {
        return new PayinOrder(details, status, statusReason, depositAddress, transfers, version);
    }

    public void assignDepositAddress(DepositAddress address, Instant now) {
        Check.required("deposit_address", address);
        moveTo(PayinStatus.AWAITING_PAYMENT, null, null, now);
        depositAddress = address;
    }

    /** Aplica TRANSFER_DETECTED y CONFIRMATIONS_UPDATED: ambos describen el mismo hecho y pueden llegar en cualquier orden. */
    public void observeTransfer(TransferObservation observation, Instant now) {
        requireDepositAddress();
        Optional<OnChainTransfer> known = find(observation.key());
        if (known.isEmpty()) {
            OnChainTransfer transfer = OnChainTransfer.observed(observation);
            transfers.add(transfer);
            evaluate(transfer, now);
            return;
        }
        OnChainTransfer transfer = known.get();
        switch (transfer.observe(observation)) {
            case REINCLUDED -> evaluate(transfer, now);
            case UPDATED -> confirmIfFinal(transfer, now);
            case NONE -> { }
        }
    }

    public ReorgOutcome revertTransfer(TransferObservation observation, Instant now) {
        requireDepositAddress();
        Optional<OnChainTransfer> known = find(observation.key());
        if (known.isEmpty()) {
            transfers.add(OnChainTransfer.alreadyReorged(observation));
            return ReorgOutcome.NO_FINANCIAL_EFFECT;
        }
        OnChainTransfer transfer = known.get();
        if (!transfer.reorg(observation)) {
            return ReorgOutcome.NO_FINANCIAL_EFFECT;
        }
        boolean wasPayment = transfer.isAllocated();
        transfer.release();
        if (status == PayinStatus.SETTLED && wasPayment) {
            moveTo(PayinStatus.ON_HOLD, StatusReason.REORG_AFTER_SETTLEMENT, transfer.key(), now);
            return ReorgOutcome.REVERSAL_REQUIRED;
        }
        if (canAwaitPaymentAgain()) {
            moveTo(PayinStatus.AWAITING_PAYMENT, StatusReason.TRANSFER_REORGED, transfer.key(), now);
        }
        return ReorgOutcome.NO_FINANCIAL_EFFECT;
    }

    /** @return la transferencia que debe acreditarse en el ledger dentro de la misma transacción */
    public OnChainTransfer settle(Instant now) {
        OnChainTransfer payment = payment().orElseThrow(() -> new InvalidTransitionException(status, PayinStatus.SETTLED));
        moveTo(PayinStatus.SETTLED, null, payment.key(), now);
        return payment;
    }

    /** @return true si la orden venció y cambió de estado */
    public boolean expireIfDue(Instant now) {
        if (now.isBefore(details.expiresAt())) {
            return false;
        }
        return switch (status) {
            case CREATED -> {
                moveTo(PayinStatus.FAILED, StatusReason.DEPOSIT_ADDRESS_UNAVAILABLE, null, now);
                yield true;
            }
            case AWAITING_PAYMENT -> {
                moveTo(PayinStatus.EXPIRED, null, null, now);
                yield true;
            }
            default -> false;
        };
    }

    public void fail(StatusReason reason, Instant now) {
        moveTo(PayinStatus.FAILED, Check.required("reason", reason), null, now);
    }

    /** Con otra transferencia viva la orden sigue en revisión: no se elige un pago de forma automática. */
    private boolean canAwaitPaymentAgain() {
        boolean notCredited = switch (status) {
            case DETECTED, CONFIRMED -> true;
            case ON_HOLD -> statusReason != StatusReason.REORG_AFTER_SETTLEMENT;
            default -> false;
        };
        return notCredited && transfers.stream().noneMatch(OnChainTransfer::isLive);
    }

    private void evaluate(OnChainTransfer transfer, Instant now) {
        switch (status) {
            case AWAITING_PAYMENT -> {
                transfer.allocate();
                Optional<StatusReason> problem = problemWith(transfer);
                if (problem.isPresent()) {
                    moveTo(PayinStatus.ON_HOLD, problem.get(), transfer.key(), now);
                } else {
                    moveTo(PayinStatus.DETECTED, null, transfer.key(), now);
                    confirmIfFinal(transfer, now);
                }
            }
            case EXPIRED -> {
                transfer.allocate();
                moveTo(PayinStatus.ON_HOLD, StatusReason.LATE_PAYMENT, transfer.key(), now);
            }
            case DETECTED, CONFIRMED ->
                    moveTo(PayinStatus.ON_HOLD, StatusReason.MULTIPLE_TRANSFERS, transfer.key(), now);
            case CREATED, SETTLED, ON_HOLD, FAILED -> { }
        }
    }

    private Optional<StatusReason> problemWith(OnChainTransfer transfer) {
        if (!transfer.lastEventAt().isBefore(details.expiresAt())) {
            return Optional.of(StatusReason.LATE_PAYMENT);
        }
        int difference = transfer.amount().compareTo(details.expectedAmount());
        if (difference == 0) {
            return Optional.empty();
        }
        return Optional.of(difference < 0 ? StatusReason.UNDERPAID : StatusReason.OVERPAID);
    }

    private void confirmIfFinal(OnChainTransfer transfer, Instant now) {
        boolean isFinal = transfer.confirmations() >= details.requiredConfirmations();
        if (status == PayinStatus.DETECTED && transfer.isAllocated() && isFinal) {
            moveTo(PayinStatus.CONFIRMED, null, transfer.key(), now);
        }
    }

    private void moveTo(PayinStatus target, StatusReason reason, TransferKey transfer, Instant now) {
        if (!status.canMoveTo(target)) {
            throw new InvalidTransitionException(status, target);
        }
        pendingChanges.add(new StatusChange(status, target, reason, transfer, now));
        status = target;
        statusReason = target == PayinStatus.ON_HOLD || target == PayinStatus.FAILED ? reason : null;
    }

    private void requireDepositAddress() {
        if (depositAddress == null) {
            throw new InvalidTransitionException(status, PayinStatus.DETECTED);
        }
    }

    private Optional<OnChainTransfer> find(TransferKey key) {
        return transfers.stream().filter(transfer -> transfer.key().equals(key)).findFirst();
    }

    public Optional<OnChainTransfer> payment() {
        return transfers.stream().filter(OnChainTransfer::isAllocated).findFirst();
    }

    /** Entrega los cambios aún no guardados y los descarta del agregado. */
    public List<StatusChange> pullStatusChanges() {
        List<StatusChange> changes = List.copyOf(pendingChanges);
        pendingChanges.clear();
        return changes;
    }

    public PayinId id() {
        return details.id();
    }

    public PayinDetails details() {
        return details;
    }

    public PayinStatus status() {
        return status;
    }

    public Optional<StatusReason> statusReason() {
        return Optional.ofNullable(statusReason);
    }

    public Optional<DepositAddress> depositAddress() {
        return Optional.ofNullable(depositAddress);
    }

    public List<OnChainTransfer> transfers() {
        return List.copyOf(transfers);
    }

    public long version() {
        return version;
    }
}
