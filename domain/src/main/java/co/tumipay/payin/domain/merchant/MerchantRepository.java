package co.tumipay.payin.domain.merchant;

import java.util.Optional;

public interface MerchantRepository {

    Optional<MerchantId> findActiveByApiKeyHash(String apiKeyHash);
}
