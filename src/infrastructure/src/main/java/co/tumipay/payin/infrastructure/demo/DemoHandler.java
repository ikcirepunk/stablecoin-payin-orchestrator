package co.tumipay.payin.infrastructure.demo;

import static org.springframework.web.reactive.function.server.ServerResponse.ok;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

@Component
@Profile("local")
class DemoHandler {

    private static final MediaType HTML = new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8);

    private final DemoStream changes;
    private final DemoApiClient api;
    private final String page;

    /** La página se lee una sola vez, al arrancar: leerla en cada petición bloquearía el event loop. */
    DemoHandler(DemoStream changes, DemoApiClient api) throws IOException {
        this.changes = changes;
        this.api = api;
        this.page = new ClassPathResource("demo/index.html").getContentAsString(StandardCharsets.UTF_8);
    }

    Mono<ServerResponse> page(ServerRequest request) {
        return ok().contentType(HTML).header(HttpHeaders.CACHE_CONTROL, "no-cache").bodyValue(page);
    }

    Mono<ServerResponse> stream(ServerRequest request) {
        return ok().contentType(MediaType.TEXT_EVENT_STREAM).body(BodyInserters.fromServerSentEvents(changes.follow()));
    }

    Mono<ServerResponse> createOrder(ServerRequest request) {
        String idempotencyKey = request.headers().firstHeader("Idempotency-Key");
        return bodyOf(request)
                .flatMap(body -> api.createOrder(idempotencyKey, body))
                .flatMap(DemoHandler::show);
    }

    Mono<ServerResponse> custodyEvent(ServerRequest request) {
        boolean forged = request.queryParam("forged").map(Boolean::parseBoolean).orElse(false);
        return bodyOf(request)
                .flatMap(event -> api.asCustody(event, forged))
                .flatMap(DemoHandler::show);
    }

    /** Siempre 200: el resultado de la llamada real viaja adentro, también cuando es un error. */
    private static Mono<ServerResponse> show(DemoApiClient.ApiCall call) {
        return ok().bodyValue(call);
    }

    private static Mono<byte[]> bodyOf(ServerRequest request) {
        return request.bodyToMono(byte[].class).defaultIfEmpty(new byte[0]);
    }
}
