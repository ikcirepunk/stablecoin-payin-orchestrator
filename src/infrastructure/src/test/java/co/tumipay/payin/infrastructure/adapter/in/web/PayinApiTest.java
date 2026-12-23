package co.tumipay.payin.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import co.tumipay.payin.domain.custody.exception.CustodyUnavailableException;
import co.tumipay.payin.infrastructure.IntegrationTest;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

@ExtendWith(OutputCaptureExtension.class)
class PayinApiTest extends IntegrationTest {

    private static final String VALID = """
            {
              "merchant_order_id": "ORDER-1",
              "expected_amount": "1000000",
              "asset": "USDC",
              "network": "ETHEREUM",
              "country": "CO",
              "webhook_url": "https://merchant.example/hook",
              "payer": {
                "document_type": "CC",
                "document_number": "1000000001",
                "full_name": "Ada Prueba",
                "email": "ada@example.com",
                "wallet_address": "0xABCDEFabcdefABCDEFabcdefABCDEFabcdefABCD"
              },
              "expires_in_minutes": 30,
              "metadata": {"cart": "77"}
            }
            """;

    private TestMerchant merchant;

    @BeforeEach
    void setUp() {
        merchant = newMerchant();
    }

    private Response create(String key, String body) {
        return exchange(http.post().uri("/v1/payins")
                .header("X-Api-Key", merchant.apiKey())
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body));
    }

    private Response get(TestMerchant as, String payinId) {
        return exchange(http.get().uri("/v1/payins/{id}", payinId).header("X-Api-Key", as.apiKey()));
    }

    private long ordersOfMerchant() {
        return jdbc.sql("SELECT count(*) FROM payin_orders WHERE merchant_id = :id")
                .param("id", merchant.id().value()).query(Long.class).single();
    }

    @Test
    void createsAnOrderAndReturnsItWithItsHistory() {
        Response created = create("key-00000001", VALID);

        assertThat(created.status()).isEqualTo(201);
        assertThat(created.body().get("code").asString()).isEqualTo("000");
        assertThat(created.body().get("message").asString()).isEqualTo("Successful operation");
        JsonNode order = created.data();
        assertThat(order.get("status").asString()).isEqualTo("AWAITING_PAYMENT");
        assertThat(order.get("deposit_address").asString()).matches("0x[0-9a-f]{40}");
        assertThat(order.get("expected_amount").isString()).isTrue();
        assertThat(order.get("decimals").asInt()).isEqualTo(6);
        assertThat(order.get("required_confirmations").asInt()).isEqualTo(64);

        String payinId = order.get("payin_id").asString();
        assertThat(created.headers().getFirst("Location")).isEqualTo("/v1/payins/" + payinId);

        JsonNode detail = get(merchant, payinId).data();
        assertThat(detail.get("transactions").isEmpty()).isTrue();
        assertThat(detail.get("metadata").get("cart").asString()).isEqualTo("77");
        assertThat(detail.get("status_history").valueStream().map(step -> step.get("to").asString()))
                .containsExactly("CREATED", "AWAITING_PAYMENT");
    }

    @Test
    void usesTheDecimalsOfTheNetwork() {
        String stellar = VALID.replace("ETHEREUM", "STELLAR")
                .replace("0xABCDEFabcdefABCDEFabcdefABCDEFabcdefABCD", "G" + "A".repeat(55));
        JsonNode order = create("key-00000001", stellar).data();

        assertThat(order.get("decimals").asInt()).isEqualTo(7);
        assertThat(order.get("deposit_address").asString()).matches("G[A-Z2-7]{55}");
    }

    @Test
    void aRepeatedRequestReturnsTheOriginalOrder() {
        String first = create("key-00000001", VALID).data().get("payin_id").asString();
        Response second = create("key-00000001", VALID);

        assertThat(second.status()).isEqualTo(200);
        assertThat(second.data().get("payin_id").asString()).isEqualTo(first);
        assertThat(ordersOfMerchant()).isOne();
    }

    @Test
    void rejectsConflictingRequests() {
        create("key-00000001", VALID);
        assertError(create("key-00000001", VALID.replace("1000000\"", "2000000\"")), 422, "401");
        assertError(create("key-00000002", VALID), 409, "400");
        assertThat(ordersOfMerchant()).isOne();
    }

    @Test
    void simultaneousIdenticalRequestsCreateOneOrder() throws Exception {
        int requests = 12;
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(requests)) {
            Callable<Response> request = () -> {
                start.await();
                return create("key-00000001", VALID);
            };
            List<Future<Response>> futures =
                    IntStream.range(0, requests).mapToObj(i -> pool.submit(request)).toList();
            start.countDown();

            List<Response> results = new java.util.ArrayList<>();
            for (Future<Response> future : futures) {
                results.add(future.get());
            }
            assertThat(results).extracting(result -> result.status())
                    .containsOnly(200, 201).containsOnlyOnce(201);
            assertThat(results.stream().map(result -> result.data().get("payin_id").asString()).distinct()).hasSize(1);
        }
        assertThat(ordersOfMerchant()).isOne();
    }

    @Test
    void recoversAfterACustodyFailure() {
        doThrow(new CustodyUnavailableException("timeout", null)).when(custody).createDepositAddress(any());
        Response first = create("key-00000001", VALID);
        assertThat(first.status()).isEqualTo(201);
        assertThat(first.data().get("status").asString()).isEqualTo("CREATED");
        assertThat(first.data().get("deposit_address").isNull()).isTrue();

        org.mockito.Mockito.reset(custody);
        Response retry = create("key-00000001", VALID);
        assertThat(retry.status()).isEqualTo(200);
        assertThat(retry.data().get("status").asString()).isEqualTo("AWAITING_PAYMENT");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
        "\"1000000\"|\"1.5\"|expected_amount",
        "\"1000000\"|\"0\"|expected_amount",
        "\"CO\"|\"ZZ\"|country",
        "https://merchant|http://merchant|webhook_url",
        "ada@example.com|not-an-email|payer.email",
        "0xABCDEF|0xZZ|payer.wallet_address",
        "\"expires_in_minutes\": 30|\"expires_in_minutes\": 0|expires_in_minutes",
        "\"merchant_order_id\": \"ORDER-1\",| |merchant_order_id"})
    void reportsTheInvalidField(String original, String replacement, String field) {
        Response result = create("key-00000001", VALID.replace(original, replacement == null ? "" : replacement));

        assertError(result, 400, "100");
        assertThat(result.data().get("errors").get(0).get("field").asString()).isEqualTo(field);
        assertThat(ordersOfMerchant()).isZero();
    }

    @Test
    void rejectsANumericAmountAndBrokenJson() {
        assertError(create("key-00000001", VALID.replace("\"1000000\"", "1000000")), 400, "101");
        assertError(create("key-00000001", "{"), 400, "101");
    }

    @Test
    void rejectsAnOversizedBody() {
        assertError(create("key-00000001", VALID.replace("ORDER-1", "x".repeat(300_000))), 413, "106");
    }

    @Test
    void doesNotEchoMetadataKeys() {
        Response result = create("key-00000001", VALID.replace("\"cart\"", "\"" + "k".repeat(41) + "\""));
        assertError(result, 400, "100");
        assertThat(result.data().get("errors").get(0).get("field").asString()).isEqualTo("metadata");
    }

    @Test
    void rejectsAnAssetNotIssuedOnTheNetwork() {
        assertError(create("key-00000001", VALID.replace("USDC", "USDT").replace("ETHEREUM", "STELLAR")), 422, "410");
    }

    @Test
    void requiresHeaders() {
        assertError(create("short", VALID), 400, "102");
        assertError(exchange(http.post().uri("/v1/payins").contentType(MediaType.APPLICATION_JSON).bodyValue("{")), 401, "200");
        assertError(get(new TestMerchant(merchant.id(), "wrong"), UUID.randomUUID().toString()), 401, "200");
    }

    @Test
    void hidesOrdersOfOtherMerchants() {
        String payinId = create("key-00000001", VALID).data().get("payin_id").asString();
        assertError(get(newMerchant(), payinId), 404, "300");
        assertError(get(merchant, UUID.randomUUID().toString()), 404, "300");
        assertError(get(merchant, "not-a-uuid"), 400, "100");
    }

    @Test
    void usesTheSameEnvelopeForHttpErrors() {
        assertError(exchange(http.get().uri("/unknown")), 404, "301");
        assertError(exchange(http.delete().uri("/v1/payins")), 405, "104");
        assertError(exchange(http.post().uri("/v1/payins").header("X-Api-Key", merchant.apiKey())
                .contentType(MediaType.TEXT_PLAIN).bodyValue("x")), 415, "105");
    }

    @Test
    void returnsAValidCorrelationIdAndReplacesAnUnsafeOne() {
        assertThat(correlationIdFor("trace-0001")).isEqualTo("trace-0001");
        assertThat(correlationIdFor("<bad value>")).matches("[0-9a-f-]{36}");
    }

    private String correlationIdFor(String received) {
        return exchange(http.get().uri("/v1/payins/{id}", UUID.randomUUID()).header("X-Api-Key", merchant.apiKey())
                .header("X-Correlation-Id", received)).headers().getFirst("X-Correlation-Id");
    }

    @Test
    void logsTheOrderWithoutPersonalDataOrSecrets(CapturedOutput output) {
        String payinId = create("key-00000001", VALID).data().get("payin_id").asString();
        create("key-00000001", VALID.replace("ada@example.com", "broken"));

        assertThat(output.getAll()).contains(payinId).contains("correlation_id");
        assertThat(output.getAll()).doesNotContain("Ada Prueba", "ada@example.com", "1000000001", merchant.apiKey());
    }
}
