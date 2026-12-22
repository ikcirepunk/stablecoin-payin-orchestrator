package co.tumipay.payin.domain.payin;

import co.tumipay.payin.domain.shared.DomainException;
import co.tumipay.payin.domain.shared.ErrorCode;

public final class InvalidTransitionException extends DomainException {

    public InvalidTransitionException(PayinStatus from, PayinStatus to) {
        super(ErrorCode.INVALID_STATE_TRANSITION, "Pay-in cannot move from " + from + " to " + to);
    }
}
