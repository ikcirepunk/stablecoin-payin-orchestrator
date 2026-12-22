package co.tumipay.payin.application.query.getpayin;

import co.tumipay.payin.application.shared.Query;
import co.tumipay.payin.domain.merchant.MerchantId;
import java.util.UUID;

public record GetPayinQuery(MerchantId merchantId, UUID payinId) implements Query<PayinView> {
}
