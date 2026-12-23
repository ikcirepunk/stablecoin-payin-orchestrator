package co.tumipay.payin.application.command.notifymerchant;

import co.tumipay.payin.application.command.notifymerchant.DeliveryAttempt.Outcome;
import co.tumipay.payin.application.command.notifymerchant.model.PendingNotification;
import co.tumipay.payin.application.command.notifymerchant.port.NotificationOutbox;
import co.tumipay.payin.application.command.notifymerchant.port.NotificationSender;
import co.tumipay.payin.application.shared.BackoffPolicy;
import co.tumipay.payin.application.shared.CommandHandler;
import co.tumipay.payin.application.shared.TransactionRunner;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/** Reserva, envía y registra el resultado. El envío ocurre sin transacción abierta. */
public final class DeliverNotificationHandler
        implements CommandHandler<DeliverNotificationCommand, Optional<DeliveryAttempt>> {

    private final NotificationOutbox outbox;
    private final NotificationSender sender;
    private final TransactionRunner transactions;
    private final BackoffPolicy backoff;
    private final Duration lease;
    private final Clock clock;

    /** @param lease debe superar el tiempo máximo de un envío; si no, dos procesos enviarían lo mismo a la vez */
    public DeliverNotificationHandler(
            NotificationOutbox outbox, NotificationSender sender, TransactionRunner transactions,
            BackoffPolicy backoff, Duration lease, Clock clock) {
        this.outbox = outbox;
        this.sender = sender;
        this.transactions = transactions;
        this.backoff = backoff;
        this.lease = lease;
        this.clock = clock;
    }

    @Override
    public Class<DeliverNotificationCommand> commandType() {
        return DeliverNotificationCommand.class;
    }

    @Override
    public Optional<DeliveryAttempt> handle(DeliverNotificationCommand command) {
        Instant now = clock.instant();
        return transactions.inTransaction(() -> outbox.claimNext(now, now.plus(lease))).map(this::deliver);
    }

    private DeliveryAttempt deliver(PendingNotification notification) {
        Optional<String> error = send(notification);
        Outcome outcome = transactions.inTransaction(() -> record(notification, error));
        return new DeliveryAttempt(
                notification.id(), notification.payinId(), notification.attempt(), outcome, error.orElse(null));
    }

    private Optional<String> send(PendingNotification notification) {
        try {
            return sender.send(notification);
        } catch (RuntimeException e) {
            // Cualquier fallo cuenta como intento: una notificación defectuosa no puede detener a las demás.
            return Optional.of("Unexpected " + e.getClass().getSimpleName());
        }
    }

    private Outcome record(PendingNotification notification, Optional<String> error) {
        Instant now = clock.instant();
        if (error.isEmpty()) {
            outbox.markDelivered(notification, now);
            return Outcome.DELIVERED;
        }
        if (backoff.isExhausted(notification.attempt())) {
            outbox.markFailed(notification, error.get());
            return Outcome.FAILED;
        }
        outbox.scheduleRetry(notification, error.get(), now.plus(backoff.delayAfter(notification.attempt())));
        return Outcome.RETRY_SCHEDULED;
    }
}
