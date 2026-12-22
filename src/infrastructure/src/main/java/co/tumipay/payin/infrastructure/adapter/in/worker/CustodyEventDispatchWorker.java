package co.tumipay.payin.infrastructure.adapter.in.worker;

import co.tumipay.payin.application.command.custodyevent.DispatchCustodyEventsCommand;
import co.tumipay.payin.infrastructure.bus.ReactiveBus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Lleva los eventos pendientes del inbox a la cola. */
@Component
class CustodyEventDispatchWorker {

    private final ReactiveBus bus;

    CustodyEventDispatchWorker(ReactiveBus bus) {
        this.bus = bus;
    }

    @Scheduled(fixedDelayString = "${payin.workers.poll-interval}")
    Flux<Integer> dispatchPendingEvents() {
        return Drain.untilEmpty(dispatchBatch());
    }

    private Mono<Integer> dispatchBatch() {
        return bus.send(new DispatchCustodyEventsCommand()).filter(published -> published > 0);
    }
}
