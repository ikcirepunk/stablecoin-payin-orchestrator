package co.tumipay.payin.domain.ledger.exception;

import co.tumipay.payin.domain.shared.enums.ErrorCode;
import co.tumipay.payin.domain.shared.exception.DomainException;

public final class InvalidReversalException extends DomainException {

    public InvalidReversalException(String message) {
        super(ErrorCode.INVALID_VALUE, message);
    }
}
