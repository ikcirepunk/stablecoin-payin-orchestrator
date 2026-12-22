package co.tumipay.payin.infrastructure.adapter.in.worker;

import co.tumipay.payin.application.command.custodyevent.ProcessCustodyEventCommand;
import co.tumipay.payin.application.command.custodyevent.ProcessedCustodyEvent;
import co.tumipay.payin.application.shared.CommandBus;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class CustodyEventWorker {

    private static final Logger log = LoggerFactory.getLogger(CustodyEventWorker.class);

    private final CommandBus commands;
    private final WorkerProperties properties;

    CustodyEventWorker(CommandBus commands, WorkerProperties properties) {
        this.commands = commands;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${payin.workers.poll-interval}")
    void processPendingEvents() {
        ConcurrentDrain.run(properties.concurrency(), this::processNext);
    }

    private boolean processNext() {
        Optional<ProcessedCustodyEvent> processed = commands.send(new ProcessCustodyEventCommand());
        processed.ifPresent(CustodyEventWorker::log);
        return processed.isPresent();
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
