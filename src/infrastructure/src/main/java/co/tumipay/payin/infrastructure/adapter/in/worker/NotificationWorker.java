package co.tumipay.payin.infrastructure.adapter.in.worker;

import co.tumipay.payin.application.command.notifymerchant.DeliverNotificationCommand;
import co.tumipay.payin.application.command.notifymerchant.DeliveryAttempt;
import co.tumipay.payin.infrastructure.bus.ReactiveBus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Component
class NotificationWorker {

    private static final Logger log = LoggerFactory.getLogger(NotificationWorker.class);

    private final ReactiveBus bus;
    private final WorkerProperties properties;

    NotificationWorker(ReactiveBus bus, WorkerProperties properties) {
        this.bus = bus;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${payin.workers.poll-interval}")
    Flux<DeliveryAttempt> deliverPendingNotifications() {
        return Drain.inParallel(properties.concurrency(), deliverNext())
                .doOnNext(NotificationWorker::log);
    }

    private Mono<DeliveryAttempt> deliverNext() {
        return bus.send(new DeliverNotificationCommand()).flatMap(Mono::justOrEmpty);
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
