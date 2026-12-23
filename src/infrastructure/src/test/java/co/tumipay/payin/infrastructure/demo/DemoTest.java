package co.tumipay.payin.infrastructure.demo;

import static org.assertj.core.api.Assertions.assertThat;

import co.tumipay.payin.infrastructure.FlowTest;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;
import tools.jackson.databind.JsonNode;

/** Los botones pasan por los endpoints reales y la página recibe los cambios sin pedirlos. */
@ActiveProfiles("local")
@TestPropertySource(properties = "payin.demo.api-key=test-only-demo-key")
class DemoTest extends FlowTest {

    private static final TestMerchant DEMO = new TestMerchant(DemoMerchant.ID, "test-only-demo-key");

    private JsonNode call(String uri, String body) {
        return exchange(http.post().uri(uri)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON).bodyValue(body)).body();
    }

    private Flux<JsonNode> follow() {
        return http.get().uri("/demo/stream").exchange()
                .expectStatus().isOk()
                .returnResult(new ParameterizedTypeReference<ServerSentEvent<JsonNode>>() { })
                .getResponseBody()
                .mapNotNull(ServerSentEvent::data);
    }

    @Test
    void servesThePageWithoutSecrets() {
        String page = http.get().uri("/demo").exchange()
                .expectStatus().isOk()
                .expectHeader().contentTypeCompatibleWith(MediaType.TEXT_HTML)
                .expectBody(String.class).returnResult().getResponseBody();
        assertThat(page).contains("Saldo del comercio").doesNotContain(DEMO.apiKey(), WEBHOOK_SECRET);
    }

    @Test
    void pushesTheBalanceWithTheMovementThatChangedIt() {
        Order order = newOrder(DEMO, "ETHEREUM", "1000000");
        long before = creditedTo(DEMO);
        StepVerifier.create(follow())
                .assertNext(snapshot -> assertThat(latest(snapshot).get("status").asString())
                        .isEqualTo("AWAITING_PAYMENT"))
                .then(() -> {
                    String event = Event.detected(order, randomTxHash()).confirmations(REQUIRED).toJson();
                    assertThat(call("/demo/custody-events", event).get("status").asInt()).isEqualTo(202);
                    processPending();
                })
                .thenConsumeWhile(snapshot -> !"SETTLED".equals(latest(snapshot).get("status").asString()))
                .assertNext(snapshot -> {
                    assertThat(latest(snapshot).get("amount").asString()).isEqualTo("1000000");
                    // El total se expresa en la escala de Stellar, con un decimal más que Ethereum.
                    assertThat(snapshot.get("balance").get("total").asString())
                            .isEqualTo(String.valueOf((before + 1_000_000) * 10));
                })
                .thenCancel()
                .verify(Duration.ofSeconds(20));
    }

    @Test
    void doesNotShowOtherMerchants() {
        newOrder(DEMO, "ETHEREUM", "1000000");
        Order foreign = newOrder();
        String reference = detail(foreign).get("merchant_order_id").asString();
        assertThat(follow().blockFirst(Duration.ofSeconds(10)).get("movements").toString()).doesNotContain(reference);
    }

    @Test
    void showsTheRealAnswerOfEachEndpoint() {
        Order order = newOrder(DEMO, "ETHEREUM", "1000000");
        String event = Event.detected(order, randomTxHash()).toJson();

        assertThat(call("/demo/custody-events?forged=true", event).get("status").asInt()).isEqualTo(401);
        assertThat(call("/demo/custody-events", event).get("response").get("data").get("duplicate").asBoolean()).isFalse();
        assertThat(call("/demo/custody-events", event).get("response").get("data").get("duplicate").asBoolean()).isTrue();
        assertThat(call("/demo/orders", "{}").get("status").asInt()).isEqualTo(400);
    }

    private static JsonNode latest(JsonNode snapshot) {
        return snapshot.get("movements").get(0);
    }
}
