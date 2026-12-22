package co.tumipay.payin.infrastructure.adapter.in.web;

import co.tumipay.payin.application.query.getpayin.PayinView;
import java.time.Instant;
import java.util.UUID;

public record PayinResponse(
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
        Instant expiresAt) {

    static PayinResponse from(PayinView view) {
        return new PayinResponse(
                view.payinId(), view.merchantOrderId(), view.status(), view.statusReason(), view.depositAddress(),
                view.network(), view.asset(), view.expectedAmount(), view.decimals(), view.requiredConfirmations(),
                view.createdAt(), view.expiresAt());
    }
}
