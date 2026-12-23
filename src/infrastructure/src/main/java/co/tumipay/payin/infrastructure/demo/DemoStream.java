package co.tumipay.payin.infrastructure.demo;

import co.tumipay.payin.infrastructure.reactive.Blocking;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

/** Empuja al navegador cada cambio del saldo y de las órdenes. Mira la base, así que ve lo que hizo cualquier hilo o proceso. */
@Component
@Profile("local")
@RequiredArgsConstructor
class DemoStream {

    private static final Duration REFRESH = Duration.ofMillis(250);
    private static final Duration HEARTBEAT = Duration.ofSeconds(15);

    private final DemoSnapshots snapshots;
    private final Sinks.Empty<Void> shutdown = Sinks.empty();

    Flux<ServerSentEvent<DemoSnapshot>> follow() {
        return Flux.interval(Duration.ZERO, REFRESH)
                .onBackpressureDrop()
                .concatMap(tick -> Blocking.call(() -> snapshots.current()), 1)
                .distinctUntilChanged()
                .map(snapshot -> ServerSentEvent.builder(snapshot).event("snapshot").build())
                .mergeWith(heartbeat())
                .takeUntilOther(shutdown.asMono());
    }

    /** Sin datos por un rato no se notaría que el navegador se fue, y se seguiría consultando la base. */
    private static Flux<ServerSentEvent<DemoSnapshot>> heartbeat() {
        return Flux.interval(HEARTBEAT).map(tick -> ServerSentEvent.<DemoSnapshot>builder().comment("ping").build());
    }

    /** Un flujo sin fin retrasaría el apagado ordenado del servidor. */
    @EventListener(ContextClosedEvent.class)
    void stop() {
        shutdown.tryEmitEmpty();
    }
}
