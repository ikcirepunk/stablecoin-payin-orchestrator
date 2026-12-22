package co.tumipay.payin.application.query.getpayin;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Los montos son texto en unidades mínimas. {@code statusReason}, {@code depositAddress} y {@code description} pueden ser nulos. */
public record PayinView(
        UUID payinId,
        String merchantOrderId,
        String status,
        String statusReason,
        String depositAddress,
        String network,
        String asset,
        String expectedAmount,
        int decimals,
        int requiredConfirmations,
        Instant createdAt,
        Instant expiresAt,
        String country,
        String description,
        Map<String, String> metadata,
        List<TransactionView> transactions,
        List<StatusChangeView> statusHistory) {

    public record TransactionView(
            String txHash, int logIndex, String fromAddress, String toAddress, String amount, long blockNumber,
            int confirmations, String status, boolean allocated, Instant lastEventAt) {
    }

    public record StatusChangeView(String from, String to, String reason, String txHash, Instant occurredAt) {
    }
}
