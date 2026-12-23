package co.tumipay.payin.domain.payin.model;

import co.tumipay.payin.domain.asset.model.AssetAmount;
import co.tumipay.payin.domain.asset.model.AssetNetworkKey;
import co.tumipay.payin.domain.merchant.model.MerchantId;
import co.tumipay.payin.domain.shared.Check;
import co.tumipay.payin.domain.shared.exception.InvalidValueException;
import java.time.Instant;
import java.util.Map;
import java.util.regex.Pattern;

/** Lo que se acuerda al crear la orden y no cambia después. {@code description} puede ser nula. */
public record PayinDetails(
        PayinId id,
        MerchantId merchantId,
        String merchantOrderId,
        AssetNetworkKey assetNetwork,
        AssetAmount expectedAmount,
        int requiredConfirmations,
        CountryCode country,
        WebhookUrl webhookUrl,
        Payer payer,
        String description,
        Map<String, String> metadata,
        Instant createdAt,
        Instant expiresAt) {

    private static final Pattern MERCHANT_ORDER_ID = Pattern.compile("[A-Za-z0-9._:-]{1,64}");
    private static final int MAX_METADATA_ENTRIES = 20;

    public PayinDetails {
        Check.required("payin_id", id);
        Check.required("merchant_id", merchantId);
        Check.matches("merchant_order_id", merchantOrderId, MERCHANT_ORDER_ID);
        Check.required("asset_network", assetNetwork);
        Check.required("expected_amount", expectedAmount);
        Check.required("country", country);
        Check.required("webhook_url", webhookUrl);
        Check.required("payer", payer);
        Check.maxLength("description", description, 255);
        Check.required("created_at", createdAt);
        Check.required("expires_at", expiresAt);
        if (requiredConfirmations < 1) {
            throw new InvalidValueException("required_confirmations", "must be at least 1");
        }
        if (!expiresAt.isAfter(createdAt)) {
            throw new InvalidValueException("expires_at", "must be after created_at");
        }
        metadata = validMetadata(metadata);
    }

    private static Map<String, String> validMetadata(Map<String, String> metadata) {
        if (metadata == null) {
            return Map.of();
        }
        if (metadata.size() > MAX_METADATA_ENTRIES) {
            throw new InvalidValueException("metadata", "must have at most " + MAX_METADATA_ENTRIES + " entries");
        }
        metadata.forEach((key, value) -> {
            Check.text("metadata", key, 40);
            Check.required("metadata", value);
            Check.maxLength("metadata", value, 255);
        });
        return Map.copyOf(metadata);
    }
}
