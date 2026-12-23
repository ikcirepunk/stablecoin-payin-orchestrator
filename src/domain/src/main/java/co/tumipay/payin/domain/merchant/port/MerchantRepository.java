package co.tumipay.payin.domain.merchant.port;

import co.tumipay.payin.domain.merchant.model.MerchantId;
import java.util.Optional;

public interface MerchantRepository {

    Optional<MerchantId> findActiveByApiKeyHash(String apiKeyHash);
}
