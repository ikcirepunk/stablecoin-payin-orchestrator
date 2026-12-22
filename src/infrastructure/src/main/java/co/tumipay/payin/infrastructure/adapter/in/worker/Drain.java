package co.tumipay.payin.infrastructure.adapter.in.worker;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Repite una tarea en varios carriles hasta que no quede trabajo. */
final class Drain {

    private static final Logger log = LoggerFactory.getLogger(Drain.class);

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
