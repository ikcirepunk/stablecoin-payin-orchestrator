package co.tumipay.payin.domain.payin;

import co.tumipay.payin.domain.shared.DomainException;
import co.tumipay.payin.domain.shared.ErrorCode;

public final class DuplicateMerchantOrderException extends DomainException {

    public DuplicateMerchantOrderException() {
        super(ErrorCode.DUPLICATE_MERCHANT_ORDER, "Merchant order id already used");
    }
}
