package co.tumipay.payin.domain.payin.exception;

import co.tumipay.payin.domain.payin.enums.PayinStatus;
import co.tumipay.payin.domain.shared.enums.ErrorCode;
import co.tumipay.payin.domain.shared.exception.DomainException;

public final class InvalidTransitionException extends DomainException {

    public InvalidTransitionException(PayinStatus from, PayinStatus to) {
        super(ErrorCode.INVALID_STATE_TRANSITION, "Pay-in cannot move from " + from + " to " + to);
    }
}
