package co.tumipay.payin.domain.asset;

import co.tumipay.payin.domain.shared.DomainException;
import co.tumipay.payin.domain.shared.ErrorCode;

public final class UnsupportedAssetNetworkException extends DomainException {

    public UnsupportedAssetNetworkException(AssetNetworkKey key) {
        super(ErrorCode.UNSUPPORTED_ASSET_NETWORK, "Asset " + key.asset().value() + " is not available on network " + key.network().value());
    }
}
