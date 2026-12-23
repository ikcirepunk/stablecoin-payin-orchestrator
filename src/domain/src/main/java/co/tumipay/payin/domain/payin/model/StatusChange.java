package co.tumipay.payin.domain.payin.model;

import co.tumipay.payin.domain.onchain.model.TransferKey;
import co.tumipay.payin.domain.payin.enums.PayinStatus;
import co.tumipay.payin.domain.payin.enums.StatusReason;
import java.time.Instant;

/** {@code from}, {@code reason} y {@code transfer} pueden ser nulos. */
public record StatusChange(
        PayinStatus from, PayinStatus to, StatusReason reason, TransferKey transfer, Instant occurredAt) {
}
