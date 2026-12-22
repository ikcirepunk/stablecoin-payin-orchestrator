package co.tumipay.payin.infrastructure.adapter.in.worker;

import co.tumipay.payin.application.command.notifymerchant.DeliverNotificationCommand;
import co.tumipay.payin.application.command.notifymerchant.DeliveryAttempt;
import co.tumipay.payin.application.shared.CommandBus;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class NotificationWorker {

    private static final Logger log = LoggerFactory.getLogger(NotificationWorker.class);

    private final CommandBus commands;
    private final WorkerProperties properties;

    NotificationWorker(CommandBus commands, WorkerProperties properties) {
        this.commands = commands;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${payin.workers.poll-interval}")
    void deliverPendingNotifications() {
        ConcurrentDrain.run(properties.concurrency(), this::deliverNext);
    }

    private boolean deliverNext() {
        Optional<DeliveryAttempt> attempt = commands.send(new DeliverNotificationCommand());
        attempt.ifPresent(NotificationWorker::log);
        return attempt.isPresent();
    }

    private static void log(DeliveryAttempt attempt) {
        Level level = switch (attempt.outcome()) {
            case DELIVERED -> Level.INFO;
            case RETRY_SCHEDULED -> Level.WARN;
            case FAILED -> Level.ERROR;
        };
        log.atLevel(level)
                .addKeyValue("notification_id", attempt.notificationId())
                .addKeyValue("payin_id", attempt.payinId().value())
                .addKeyValue("attempt", attempt.attempt())
                .addKeyValue("outcome", attempt.outcome())
                .addKeyValue("detail", attempt.error())
                .log("Merchant notification attempted");
    }
}
