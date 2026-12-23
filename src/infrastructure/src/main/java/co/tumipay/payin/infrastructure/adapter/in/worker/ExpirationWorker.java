package co.tumipay.payin.infrastructure.adapter.in.worker;

import co.tumipay.payin.application.command.expirepayins.ExpirePayinsCommand;
import co.tumipay.payin.domain.payin.model.PayinId;
import co.tumipay.payin.infrastructure.bus.ReactiveBus;
import java.util.List;
import java.util.function.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Component
@RequiredArgsConstructor
@Slf4j
class ExpirationWorker {

    private final ReactiveBus bus;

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
