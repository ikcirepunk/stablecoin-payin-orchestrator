package co.tumipay.payin.domain.custody.model;

import co.tumipay.payin.domain.asset.model.AssetNetworkKey;
import co.tumipay.payin.domain.payin.model.PayinId;
import co.tumipay.payin.domain.shared.Check;

public record DepositAddressRequest(PayinId payinId, AssetNetworkKey assetNetwork) {

    public DepositAddressRequest {
        Check.required("payin_id", payinId);
        Check.required("asset_network", assetNetwork);
    }
}
