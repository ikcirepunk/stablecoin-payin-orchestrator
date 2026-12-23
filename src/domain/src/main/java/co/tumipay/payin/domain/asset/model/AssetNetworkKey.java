package co.tumipay.payin.domain.asset.model;

import co.tumipay.payin.domain.shared.Check;

/** Un activo en una red concreta. Los montos solo son comparables dentro de la misma combinación. */
public record AssetNetworkKey(AssetCode asset, NetworkCode network) {

    public AssetNetworkKey {
        Check.required("asset", asset);
        Check.required("network", network);
    }
}
