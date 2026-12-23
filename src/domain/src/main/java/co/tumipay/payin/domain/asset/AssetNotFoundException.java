package co.tumipay.payin.domain.asset;

import co.tumipay.payin.domain.shared.DomainException;
import co.tumipay.payin.domain.shared.ErrorCode;

public final class AssetNotFoundException extends DomainException {

    public AssetNotFoundException() {
        super(ErrorCode.ASSET_NOT_FOUND, "Asset not found");
    }
}
