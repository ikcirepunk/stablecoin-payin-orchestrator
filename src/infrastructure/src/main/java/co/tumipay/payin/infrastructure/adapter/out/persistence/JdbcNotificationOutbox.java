package co.tumipay.payin.infrastructure.adapter.out.persistence;

import co.tumipay.payin.application.command.notifymerchant.model.PendingNotification;
import co.tumipay.payin.application.command.notifymerchant.port.NotificationOutbox;
import co.tumipay.payin.domain.merchant.model.MerchantId;
import co.tumipay.payin.domain.payin.model.PayinId;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** El número de intento identifica la reserva: un proceso que perdió la suya no altera el resultado de otro. */
@Repository
@Transactional(propagation = Propagation.MANDATORY)
@RequiredArgsConstructor
class JdbcNotificationOutbox implements NotificationOutbox {

    private final JdbcClient jdbc;

    @Override
    public Optional<PendingNotification> claimNext(Instant now, Instant leaseUntil) {
        return jdbc.sql("""
                        UPDATE outbox_messages m
                           SET attempts = m.attempts + 1, next_attempt_at = :leaseUntil
                          FROM payin_orders o
                         WHERE o.id = m.payin_id
                           AND m.id = (
                               SELECT id FROM outbox_messages
                                WHERE status = 'PENDING' AND next_attempt_at <= :now
                                ORDER BY next_attempt_at, id
                                LIMIT 1 FOR UPDATE SKIP LOCKED)
                        RETURNING m.id, m.payin_id, o.merchant_id, o.webhook_url, m.payload, m.attempts
                        """)
                .param("now", now.atOffset(ZoneOffset.UTC))
                .param("leaseUntil", leaseUntil.atOffset(ZoneOffset.UTC))
                .query((row, index) -> new PendingNotification(
                        row.getObject("id", UUID.class), new PayinId(row.getObject("payin_id", UUID.class)),
                        new MerchantId(row.getObject("merchant_id", UUID.class)), row.getString("webhook_url"),
                        row.getString("payload"), row.getInt("attempts")))
                .optional();
    }

    @Override
    public void markDelivered(PendingNotification notification, Instant now) {
        jdbc.sql("""
                        UPDATE outbox_messages SET status = 'DELIVERED', delivered_at = :now, last_error = NULL
                         WHERE id = :id AND status = 'PENDING' AND attempts = :attempt
                        """)
                .param("now", now.atOffset(ZoneOffset.UTC))
                .param("id", notification.id())
                .param("attempt", notification.attempt())
                .update();
    }

    @Override
    public void scheduleRetry(PendingNotification notification, String error, Instant nextAttemptAt) {
        jdbc.sql("""
                        UPDATE outbox_messages SET next_attempt_at = :next, last_error = left(:error, 500)
                         WHERE id = :id AND status = 'PENDING' AND attempts = :attempt
                        """)
                .param("next", nextAttemptAt.atOffset(ZoneOffset.UTC))
                .param("error", error)
                .param("id", notification.id())
                .param("attempt", notification.attempt())
                .update();
    }

    @Override
    public void markFailed(PendingNotification notification, String error) {
        jdbc.sql("""
                        UPDATE outbox_messages SET status = 'FAILED', last_error = left(:error, 500)
                         WHERE id = :id AND status = 'PENDING' AND attempts = :attempt
                        """)
                .param("error", error)
                .param("id", notification.id())
                .param("attempt", notification.attempt())
                .update();
    }
}
