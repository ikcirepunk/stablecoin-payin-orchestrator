package co.tumipay.payin.application.query.getbalance;

import co.tumipay.payin.application.shared.Query;
import co.tumipay.payin.domain.asset.model.AssetCode;
import co.tumipay.payin.domain.merchant.model.MerchantId;

public record GetBalanceQuery(MerchantId merchantId, AssetCode asset) implements Query<BalanceView> {
}
