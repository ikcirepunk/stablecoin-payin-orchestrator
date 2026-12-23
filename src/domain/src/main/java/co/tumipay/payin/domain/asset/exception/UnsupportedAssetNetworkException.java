package co.tumipay.payin.domain.asset.exception;

import co.tumipay.payin.domain.asset.model.AssetNetworkKey;
import co.tumipay.payin.domain.shared.enums.ErrorCode;
import co.tumipay.payin.domain.shared.exception.DomainException;

public final class UnsupportedAssetNetworkException extends DomainException {

    public UnsupportedAssetNetworkException(AssetNetworkKey key) {
        super(ErrorCode.UNSUPPORTED_ASSET_NETWORK, "Asset " + key.asset().value() + " is not available on network " + key.network().value());
    }
}
