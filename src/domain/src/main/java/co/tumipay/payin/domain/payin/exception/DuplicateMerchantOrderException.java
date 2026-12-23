package co.tumipay.payin.domain.payin.exception;

import co.tumipay.payin.domain.shared.enums.ErrorCode;
import co.tumipay.payin.domain.shared.exception.DomainException;

public final class DuplicateMerchantOrderException extends DomainException {

    public DuplicateMerchantOrderException() {
        super(ErrorCode.DUPLICATE_MERCHANT_ORDER, "Merchant order id already used");
    }
}
