package co.tumipay.payin.infrastructure.demo;

import co.tumipay.payin.domain.merchant.model.MerchantId;
import co.tumipay.payin.infrastructure.security.ApiKeyHasher;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

/** Crea el comercio de demostración. Solo existe en el perfil local y su clave viene del entorno. */
@Component
@Profile("local")
class DemoMerchant implements ApplicationRunner {

    static final MerchantId ID = new MerchantId(UUID.fromString("00000000-0000-4000-8000-000000000001"));

    private final JdbcClient jdbc;
    private final String apiKey;

    DemoMerchant(JdbcClient jdbc, @Value("${payin.demo.api-key}") String apiKey) {
        Assert.hasText(apiKey, "PAYIN_DEMO_API_KEY must be set to use the local profile");
        this.jdbc = jdbc;
        this.apiKey = apiKey;
    }

    @Override
    public void run(ApplicationArguments args) {
        jdbc.sql("""
                        INSERT INTO merchants (id, name, api_key_hash) VALUES (:id, 'Demo Merchant', :hash)
                        ON CONFLICT (id) DO UPDATE SET api_key_hash = excluded.api_key_hash
                        """)
                .param("id", ID.value())
                .param("hash", ApiKeyHasher.hash(apiKey))
                .update();
    }
}
