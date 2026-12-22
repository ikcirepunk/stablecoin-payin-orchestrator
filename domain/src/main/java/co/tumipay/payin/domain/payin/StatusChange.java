package co.tumipay.payin.domain.payin;

import co.tumipay.payin.domain.onchain.TransferKey;
import java.time.Instant;

/** {@code from}, {@code reason} y {@code transfer} pueden ser nulos. */
public record StatusChange(
        PayinStatus from, PayinStatus to, StatusReason reason, TransferKey transfer, Instant occurredAt) {
}
