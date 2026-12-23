package co.tumipay.payin.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import co.tumipay.payin.domain.ledger.port.LedgerRepository;
import co.tumipay.payin.domain.merchant.model.MerchantId;
import co.tumipay.payin.infrastructure.adapter.out.custody.CustodyAdapter;
import co.tumipay.payin.infrastructure.security.ApiKeyHasher;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.reactive.server.EntityExchangeResult;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Una sola base, una sola cola y un solo servidor real para todas las pruebas. Cada prueba usa su propio comercio. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient(timeout = "30s")
public abstract class IntegrationTest {

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    @ServiceConnection
    static final RabbitMQContainer RABBITMQ = new RabbitMQContainer("rabbitmq:4-management-alpine");

    static {
        Startables.deepStart(POSTGRES, RABBITMQ).join();
    }

    @Autowired
    protected JdbcClient jdbc;
    @Autowired
    protected WebTestClient http;
    @Autowired
    protected JsonMapper json;

    @MockitoSpyBean
    protected CustodyAdapter custody;

    @MockitoSpyBean
    protected LedgerRepository ledger;

    public record TestMerchant(MerchantId id, String apiKey) {
    }

    protected record Response(int status, HttpHeaders headers, JsonNode body) {

        public JsonNode data() {
            return body.get("data");
        }
    }

    protected Response exchange(WebTestClient.RequestHeadersSpec<?> request) {
        EntityExchangeResult<byte[]> result = request.exchange().expectBody().returnResult();
        return new Response(
                result.getStatus().value(), result.getResponseHeaders(), json.readTree(result.getResponseBody()));
    }

    protected static void assertError(Response response, int status, String code) {
        assertThat(response.status()).isEqualTo(status);
        assertThat(response.body().get("code").asString()).isEqualTo(code);
    }

    protected TestMerchant newMerchant() {
        UUID id = UUID.randomUUID();
        String apiKey = "test-" + UUID.randomUUID();
        int inserted = jdbc.sql("INSERT INTO merchants (id, name, api_key_hash) VALUES (:id, 'Test', :hash)")
                .param("id", id).param("hash", ApiKeyHasher.hash(apiKey)).update();
        assertThat(inserted).isOne();
        return new TestMerchant(new MerchantId(id), apiKey);
    }
}
