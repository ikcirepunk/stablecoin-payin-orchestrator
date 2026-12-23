package co.tumipay.payin.infrastructure.adapter.in.worker;

import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Repite una tarea en varios carriles hasta que no quede trabajo. */
@Slf4j
final class Drain {

    private Drain() {
    }

    /** @param next procesa un elemento y lo devuelve; vacío cuando no hay nada pendiente */
    static <T> Flux<T> inParallel(int lanes, Mono<T> next) {
        return Flux.range(1, lanes).flatMap(lane -> untilEmpty(next), lanes);
    }

    static <T> Flux<T> untilEmpty(Mono<T> next) {
        return next.expand(processed -> next).onErrorResume(Drain::waitForTheNextCycle);
    }

    /** Por ejemplo, la base no responde. */
    private static <T> Mono<T> waitForTheNextCycle(Throwable error) {
        log.error("Background work stopped until the next cycle", error);
        return Mono.empty();
    }
}
