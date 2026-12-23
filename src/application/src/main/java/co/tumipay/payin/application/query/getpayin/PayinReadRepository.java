package co.tumipay.payin.application.query.getpayin;

import co.tumipay.payin.domain.merchant.model.MerchantId;
import java.util.Optional;
import java.util.UUID;

public interface PayinReadRepository {

    Optional<PayinView> find(MerchantId merchantId, UUID payinId);
}
