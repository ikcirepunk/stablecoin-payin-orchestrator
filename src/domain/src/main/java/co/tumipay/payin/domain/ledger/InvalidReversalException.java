package co.tumipay.payin.domain.ledger;

import co.tumipay.payin.domain.shared.DomainException;
import co.tumipay.payin.domain.shared.ErrorCode;

public final class InvalidReversalException extends DomainException {

    public InvalidReversalException(String message) {
        super(ErrorCode.INVALID_VALUE, message);
    }
}
