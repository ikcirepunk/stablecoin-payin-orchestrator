package co.tumipay.payin.infrastructure.adapter.in.worker;

import co.tumipay.payin.application.command.expirepayins.ExpirePayinsCommand;
import co.tumipay.payin.domain.payin.PayinId;
import co.tumipay.payin.infrastructure.bus.ReactiveBus;
import java.util.List;
import java.util.function.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Component
class ExpirationWorker {

    private static final Logger log = LoggerFactory.getLogger(ExpirationWorker.class);

    private final ReactiveBus bus;

    ExpirationWorker(ReactiveBus bus) {
        this.bus = bus;
    }

    @Scheduled(fixedDelayString = "${payin.workers.expiration-interval}")
    Flux<PayinId> expireOverduePayins() {
        return Drain.untilEmpty(expireBatch())
                .flatMapIterable(batch -> batch)
                .doOnNext(id -> log.atInfo().addKeyValue("payin_id", id.value()).log("Overdue pay-in closed"));
    }

    private Mono<List<PayinId>> expireBatch() {
        return bus.send(new ExpirePayinsCommand()).filter(Predicate.not(List::isEmpty));
    }
}
