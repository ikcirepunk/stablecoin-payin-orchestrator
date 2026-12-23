package co.tumipay.payin.domain.payin;

import co.tumipay.payin.domain.shared.DomainException;
import co.tumipay.payin.domain.shared.ErrorCode;

public final class PayinNotFoundException extends DomainException {

    public PayinNotFoundException() {
        super(ErrorCode.PAYIN_NOT_FOUND, "Pay-in not found");
    }
}
