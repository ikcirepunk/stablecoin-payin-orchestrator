package co.tumipay.payin.domain.asset.exception;

import co.tumipay.payin.domain.shared.enums.ErrorCode;
import co.tumipay.payin.domain.shared.exception.DomainException;

public final class AssetNotFoundException extends DomainException {

    public AssetNotFoundException() {
        super(ErrorCode.ASSET_NOT_FOUND, "Asset not found");
    }
}
