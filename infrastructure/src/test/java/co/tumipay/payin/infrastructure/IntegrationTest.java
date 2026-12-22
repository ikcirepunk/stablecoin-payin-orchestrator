package co.tumipay.payin.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import co.tumipay.payin.domain.ledger.LedgerRepository;
import co.tumipay.payin.domain.merchant.MerchantId;
import co.tumipay.payin.infrastructure.adapter.out.custody.CustodyAdapter;
import co.tumipay.payin.infrastructure.security.ApiKeyHasher;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Una sola base y un solo contexto para todas las pruebas. Cada prueba usa su propio comercio. */
@SpringBootTest
@AutoConfigureMockMvc
public abstract class IntegrationTest {

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    static {
        POSTGRES.start();
    }

    @Autowired
    protected JdbcClient jdbc;

    @MockitoSpyBean
    protected CustodyAdapter custody;

    @MockitoSpyBean
    protected LedgerRepository ledger;

    public record TestMerchant(MerchantId id, String apiKey) {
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
