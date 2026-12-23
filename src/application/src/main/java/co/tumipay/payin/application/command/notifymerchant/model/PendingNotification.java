package co.tumipay.payin.application.command.notifymerchant.model;

import co.tumipay.payin.domain.merchant.model.MerchantId;
import co.tumipay.payin.domain.payin.model.PayinId;
import java.util.UUID;

/** @param attempt número de este intento, desde 1 */
public record PendingNotification(
        UUID id, PayinId payinId, MerchantId merchantId, String url, String payload, int attempt) {
}
