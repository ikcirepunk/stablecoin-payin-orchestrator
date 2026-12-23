package co.tumipay.payin.application.query.getpayin.port;

import co.tumipay.payin.application.query.getpayin.PayinView;
import co.tumipay.payin.domain.merchant.model.MerchantId;
import java.util.Optional;
import java.util.UUID;

public interface PayinReadRepository {

    Optional<PayinView> find(MerchantId merchantId, UUID payinId);
}
