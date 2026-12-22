package co.tumipay.payin.infrastructure.adapter.in.worker;

import co.tumipay.payin.application.command.custodyevent.ProcessCustodyEventCommand;
import co.tumipay.payin.application.command.custodyevent.ProcessedCustodyEvent;
import co.tumipay.payin.infrastructure.bus.ReactiveBus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Component
class CustodyEventWorker {

    private static final Logger log = LoggerFactory.getLogger(CustodyEventWorker.class);

    private final ReactiveBus bus;
    private final WorkerProperties properties;

    CustodyEventWorker(ReactiveBus bus, WorkerProperties properties) {
        this.bus = bus;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${payin.workers.poll-interval}")
    Flux<ProcessedCustodyEvent> processPendingEvents() {
        return Drain.inParallel(properties.concurrency(), processNext())
                .doOnNext(CustodyEventWorker::log);
    }

    private Mono<ProcessedCustodyEvent> processNext() {
        return bus.send(new ProcessCustodyEventCommand()).flatMap(Mono::justOrEmpty);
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
