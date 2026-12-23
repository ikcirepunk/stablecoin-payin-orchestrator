package co.tumipay.payin.application.command.createpayin.model;

import co.tumipay.payin.domain.merchant.model.MerchantId;
import co.tumipay.payin.domain.payin.model.PayinId;
import java.time.Instant;

public record IdempotencyRecord(
        MerchantId merchantId, String key, String fingerprint, PayinId payinId, Instant createdAt) {
}
