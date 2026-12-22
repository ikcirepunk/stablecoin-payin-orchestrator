package co.tumipay.payin.infrastructure.reactive;

import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Frontera entre el mundo reactivo y el bloqueante. JPA y JDBC ocupan el hilo mientras la base responde;
 * aquí se los lleva a hilos propios para que el event loop nunca espere.
 */
public final class Blocking {

    private Blocking() {
    }

    /**
     * Lo que empieza, termina: si el cliente se desconecta, su petición se cancela, pero interrumpir el hilo
     * cortaría la transacción y su conexión a la base.
     */
    public static <T> Mono<T> call(Supplier<T> work) {
        boolean suppressCancel = true;
        return Mono.fromFuture(() -> CompletableFuture.supplyAsync(work, Blocking::onItsOwnThread), suppressCancel);
    }

    private static void onItsOwnThread(Runnable work) {
        Schedulers.boundedElastic().schedule(work);
    }
}
