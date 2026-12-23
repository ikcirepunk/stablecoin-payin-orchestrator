package co.tumipay.payin.application.command.notifymerchant.port;

import co.tumipay.payin.application.command.notifymerchant.model.PendingNotification;
import java.time.Instant;
import java.util.Optional;

public interface NotificationOutbox {

    /**
     * Reserva una notificación hasta {@code leaseUntil} y cuenta el intento. Si el proceso muere antes de
     * registrar el resultado, otro la toma cuando vence la reserva.
     */
    Optional<PendingNotification> claimNext(Instant now, Instant leaseUntil);

    void markDelivered(PendingNotification notification, Instant now);

    void scheduleRetry(PendingNotification notification, String error, Instant nextAttemptAt);

    void markFailed(PendingNotification notification, String error);
}
