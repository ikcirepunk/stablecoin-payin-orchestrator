package co.tumipay.payin.application.command.createpayin;

import co.tumipay.payin.application.shared.Command;
import co.tumipay.payin.domain.merchant.model.MerchantId;
import java.util.Map;

/** {@code description}, {@code expiresInMinutes}, {@code metadata} y la wallet del pagador son opcionales. */
public record CreatePayinCommand(
        MerchantId merchantId,
        String idempotencyKey,
        String merchantOrderId,
        String expectedAmount,
        String asset,
        String network,
        String country,
        String webhookUrl,
        PayerData payer,
        String description,
        Integer expiresInMinutes,
        Map<String, String> metadata) implements Command<CreatePayinResult> {

    public record PayerData(
            String documentType, String documentNumber, String fullName, String email, String walletAddress) {

        @Override
        public String toString() {
            return "PayerData[redacted]";
        }
    }
}
