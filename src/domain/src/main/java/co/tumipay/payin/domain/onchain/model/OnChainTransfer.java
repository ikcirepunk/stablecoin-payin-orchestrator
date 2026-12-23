package co.tumipay.payin.domain.onchain.model;

import co.tumipay.payin.domain.asset.model.AssetAmount;
import co.tumipay.payin.domain.asset.model.BlockchainAddress;
import co.tumipay.payin.domain.onchain.enums.TransferStatus;
import co.tumipay.payin.domain.shared.exception.InvalidValueException;
import java.time.Instant;

/** Estado conocido de una transferencia. Absorbe eventos repetidos y desordenados. */
public final class OnChainTransfer {

    public enum Change { NONE, UPDATED, REINCLUDED }

    private final TransferKey key;
    private final BlockchainAddress from;
    private final BlockchainAddress to;
    private final AssetAmount amount;
    private long blockNumber;
    private int confirmations;
    private TransferStatus status;
    private boolean allocated;
    private Instant lastEventAt;

    private OnChainTransfer(
            TransferKey key, BlockchainAddress from, BlockchainAddress to, AssetAmount amount,
            long blockNumber, int confirmations, TransferStatus status, boolean allocated, Instant lastEventAt) {
        this.key = key;
        this.from = from;
        this.to = to;
        this.amount = amount;
        this.blockNumber = blockNumber;
        this.confirmations = confirmations;
        this.status = status;
        this.allocated = allocated;
        this.lastEventAt = lastEventAt;
    }

    public static OnChainTransfer observed(TransferObservation observation) {
        return from(observation, TransferStatus.OBSERVED);
    }

    /** El reorg llegó antes que la detección: se recuerda para descartar la detección atrasada. */
    public static OnChainTransfer alreadyReorged(TransferObservation observation) {
        return from(observation, TransferStatus.REORGED);
    }

    public static OnChainTransfer restore(TransferObservation last, TransferStatus status, boolean allocated) {
        OnChainTransfer transfer = from(last, status);
        transfer.allocated = allocated;
        return transfer;
    }

    private static OnChainTransfer from(TransferObservation o, TransferStatus status) {
        return new OnChainTransfer(
                o.key(), o.from(), o.to(), o.amount(), o.blockNumber(), o.confirmations(), status, false, o.occurredAt());
    }

    public Change observe(TransferObservation observation) {
        requireSameTransfer(observation);
        boolean newer = observation.occurredAt().isAfter(lastEventAt);

        if (status == TransferStatus.REORGED) {
            if (!newer) {
                return Change.NONE;
            }
            status = TransferStatus.OBSERVED;
            replaceWith(observation);
            return Change.REINCLUDED;
        }

        boolean movedToAnotherBlock = observation.blockNumber() != blockNumber;
        if (movedToAnotherBlock) {
            if (!newer) {
                return Change.NONE;
            }
            replaceWith(observation);
            return Change.UPDATED;
        }

        boolean progressed = observation.confirmations() > confirmations;
        confirmations = Math.max(confirmations, observation.confirmations());
        lastEventAt = newer ? observation.occurredAt() : lastEventAt;
        return progressed ? Change.UPDATED : Change.NONE;
    }

    /** @return false si el reorg ya se conocía o si un evento más reciente demuestra que la transferencia sigue viva */
    public boolean reorg(TransferObservation observation) {
        requireSameTransfer(observation);
        boolean stale = observation.occurredAt().isBefore(lastEventAt);
        if (stale) {
            return false;
        }
        lastEventAt = observation.occurredAt();
        if (status == TransferStatus.REORGED) {
            return false;
        }
        status = TransferStatus.REORGED;
        return true;
    }

    public void allocate() {
        allocated = true;
    }

    public void release() {
        allocated = false;
    }

    private void replaceWith(TransferObservation observation) {
        blockNumber = observation.blockNumber();
        confirmations = observation.confirmations();
        lastEventAt = observation.occurredAt();
    }

    private void requireSameTransfer(TransferObservation o) {
        boolean same = key.equals(o.key()) && from.equals(o.from()) && to.equals(o.to()) && amount.equals(o.amount());
        if (!same) {
            throw new InvalidValueException("transfer", "contradicts the data already recorded for the same tx_hash and log_index");
        }
    }

    public boolean isLive() {
        return status == TransferStatus.OBSERVED;
    }

    public TransferKey key() {
        return key;
    }

    public BlockchainAddress from() {
        return from;
    }

    public BlockchainAddress to() {
        return to;
    }

    public AssetAmount amount() {
        return amount;
    }

    public long blockNumber() {
        return blockNumber;
    }

    public int confirmations() {
        return confirmations;
    }

    public TransferStatus status() {
        return status;
    }

    public boolean isAllocated() {
        return allocated;
    }

    public Instant lastEventAt() {
        return lastEventAt;
    }
}
