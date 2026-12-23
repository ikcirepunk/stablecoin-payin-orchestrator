package co.tumipay.payin.infrastructure.demo;

import co.tumipay.payin.infrastructure.security.HmacSignature;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;

/**
 * Llama a los endpoints reales del servicio, como lo harían el comercio y la custodia. Las claves se agregan
 * aquí para que nunca lleguen al navegador.
 */
@Component
@Profile("local")
class DemoApiClient {

    private static final String CUSTODY_WEBHOOK = "/v1/webhooks/custody/simulated";

    private final WebClient http = WebClient.create();
    private final Environment environment;
    private final Clock clock;
    private final String apiKey;
    private final String custodySecret;

    DemoApiClient(
            Environment environment, Clock clock, @Value("${payin.demo.api-key}") String apiKey,
            @Value("${payin.custody-webhook.secrets.simulated}") String custodySecret) {
        this.environment = environment;
        this.clock = clock;
        this.apiKey = apiKey;
        this.custodySecret = custodySecret;
    }

    record ApiCall(int status, JsonNode response) {
    }

    Mono<ApiCall> createOrder(String idempotencyKey, byte[] order) {
        return perform(post("/v1/payins")
                .header("X-Api-Key", apiKey)
                .header("Idempotency-Key", idempotencyKey)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(order));
    }

    /** @param forged firma con otro secreto, para mostrar que el webhook lo rechaza */
    Mono<ApiCall> asCustody(byte[] event, boolean forged) {
        String timestamp = String.valueOf(clock.instant().getEpochSecond());
        String secret = forged ? "another-secret" : custodySecret;
        return perform(post(CUSTODY_WEBHOOK)
                .header("X-Timestamp", timestamp)
                .header("X-Signature", HmacSignature.sign(secret, timestamp, event))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(event));
    }

    /** Con la IP en vez de "localhost" no hay consulta DNS, que bloquearía el event loop. */
    private WebClient.RequestBodySpec post(String path) {
        return http.post().uri("http://127.0.0.1:" + environment.getRequiredProperty("local.server.port") + path);
    }

    private static Mono<ApiCall> perform(WebClient.RequestHeadersSpec<?> call) {
        return call.exchangeToMono(response -> response.bodyToMono(JsonNode.class)
                .map(body -> new ApiCall(response.statusCode().value(), body)));
    }
}
