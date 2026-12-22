package co.tumipay.payin.application.command.createpayin;

import co.tumipay.payin.domain.merchant.MerchantId;
import co.tumipay.payin.domain.payin.PayinId;
import java.time.Instant;

public record IdempotencyRecord(
        MerchantId merchantId, String key, String fingerprint, PayinId payinId, Instant createdAt) {
}
