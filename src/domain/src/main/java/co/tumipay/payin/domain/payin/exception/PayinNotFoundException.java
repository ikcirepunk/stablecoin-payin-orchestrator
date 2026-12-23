package co.tumipay.payin.domain.payin.exception;

import co.tumipay.payin.domain.shared.enums.ErrorCode;
import co.tumipay.payin.domain.shared.exception.DomainException;

public final class PayinNotFoundException extends DomainException {

    public PayinNotFoundException() {
        super(ErrorCode.PAYIN_NOT_FOUND, "Pay-in not found");
    }
}
