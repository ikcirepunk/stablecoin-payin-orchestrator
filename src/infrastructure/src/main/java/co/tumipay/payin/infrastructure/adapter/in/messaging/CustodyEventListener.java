package co.tumipay.payin.infrastructure.adapter.in.messaging;

import co.tumipay.payin.application.command.custodyevent.ProcessCustodyEventCommand;
import co.tumipay.payin.application.command.custodyevent.ProcessedCustodyEvent;
import co.tumipay.payin.application.shared.CommandBus;
import co.tumipay.payin.infrastructure.messaging.CustodyEventsQueue;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Procesa los eventos que llegan por la cola, en hilos propios de RabbitMQ y no en el event loop.
 * Si algo falla, el mensaje se descarta: el evento sigue pendiente en el inbox y se publica de nuevo.
 */
@Component
class CustodyEventListener {

    private static final Logger log = LoggerFactory.getLogger(CustodyEventListener.class);

    private final CommandBus commands;

    CustodyEventListener(CommandBus commands) {
        this.commands = commands;
    }

    @RabbitListener(
            id = CustodyEventsQueue.NAME, queues = CustodyEventsQueue.NAME,
            concurrency = "${payin.workers.concurrency}", autoStartup = "${payin.workers.enabled}")
    void process(String eventId) {
        commands.send(new ProcessCustodyEventCommand(UUID.fromString(eventId))).ifPresent(CustodyEventListener::log);
    }

    private static void log(ProcessedCustodyEvent event) {
        Level level = switch (event.outcome()) {
            case APPLIED -> Level.INFO;
            case CONTENDED -> Level.DEBUG;
            case UNMATCHED, RETRY_SCHEDULED -> Level.WARN;
            case FAILED -> Level.ERROR;
        };
        log.atLevel(level)
                .addKeyValue("correlation_id", event.correlationId())
                .addKeyValue("event_id", event.eventId())
                .addKeyValue("payin_id", event.payinId() == null ? null : event.payinId().value())
                .addKeyValue("tx_hash", event.txHash())
                .addKeyValue("outcome", event.outcome())
                .addKeyValue("detail", event.detail())
                .log("Custody event processed");
    }
}
