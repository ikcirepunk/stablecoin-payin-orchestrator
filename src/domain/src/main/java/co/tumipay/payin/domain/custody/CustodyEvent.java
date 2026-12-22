package co.tumipay.payin.domain.custody;

import co.tumipay.payin.domain.asset.AssetAmount;
import co.tumipay.payin.domain.asset.NetworkCode;
import co.tumipay.payin.domain.onchain.TransferKey;
import co.tumipay.payin.domain.shared.Check;
import co.tumipay.payin.domain.shared.InvalidValueException;
import java.time.Instant;

/**
 * Evento tal como lo describe el proveedor. Las direcciones y el activo siguen siendo texto:
 * su formato depende de la red, que puede no estar registrada.
 */
public record CustodyEvent(
        String provider,
        String eventId,
        CustodyEventType type,
        TransferKey transfer,
        String fromAddress,
        String toAddress,
        String assetReference,
        AssetAmount amount,
        long blockNumber,
        int confirmations,
        Instant occurredAt) {

    public CustodyEvent {
        Check.text("provider", provider, 40);
        Check.text("event_id", eventId, 128);
        Check.required("event_type", type);
        Check.required("transfer", transfer);
        Check.text("from_address", fromAddress, 128);
        Check.text("to_address", toAddress, 128);
        Check.text("asset", assetReference, 128);
        Check.required("amount", amount);
        Check.required("occurred_at", occurredAt);
        if (blockNumber < 0) {
            throw new InvalidValueException("block_number", "must not be negative");
        }
        if (confirmations < 0) {
            throw new InvalidValueException("confirmations", "must not be negative");
        }
    }

    public NetworkCode network() {
        return transfer.network();
    }
}
