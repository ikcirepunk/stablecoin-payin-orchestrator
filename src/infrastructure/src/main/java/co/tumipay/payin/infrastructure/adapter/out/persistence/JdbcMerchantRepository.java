package co.tumipay.payin.infrastructure.adapter.out.persistence;

import co.tumipay.payin.domain.merchant.model.MerchantId;
import co.tumipay.payin.domain.merchant.port.MerchantRepository;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
class JdbcMerchantRepository implements MerchantRepository {

    private final JdbcClient jdbc;

    @Override
    public Optional<MerchantId> findActiveByApiKeyHash(String apiKeyHash) {
        return jdbc.sql("SELECT id FROM merchants WHERE api_key_hash = :hash AND active")
                .param("hash", apiKeyHash)
                .query(UUID.class)
                .optional()
                .map(MerchantId::new);
    }
}
