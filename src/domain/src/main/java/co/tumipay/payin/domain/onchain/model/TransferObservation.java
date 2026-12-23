package co.tumipay.payin.domain.onchain.model;

import co.tumipay.payin.domain.asset.model.AssetAmount;
import co.tumipay.payin.domain.asset.model.BlockchainAddress;
import co.tumipay.payin.domain.shared.Check;
import co.tumipay.payin.domain.shared.exception.InvalidValueException;
import java.time.Instant;

/** Lo que un evento del proveedor afirma sobre una transferencia en un momento dado. */
public record TransferObservation(
        TransferKey key,
        BlockchainAddress from,
        BlockchainAddress to,
        AssetAmount amount,
        long blockNumber,
        int confirmations,
        Instant occurredAt) {

    public TransferObservation {
        Check.required("key", key);
        Check.required("from_address", from);
        Check.required("to_address", to);
        Check.required("amount", amount);
        Check.required("occurred_at", occurredAt);
        if (blockNumber < 0) {
            throw new InvalidValueException("block_number", "must not be negative");
        }
        if (confirmations < 0) {
            throw new InvalidValueException("confirmations", "must not be negative");
        }
    }
}
