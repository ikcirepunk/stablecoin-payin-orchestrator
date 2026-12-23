package co.tumipay.payin.domain.payin.exception;

import co.tumipay.payin.domain.shared.enums.ErrorCode;
import co.tumipay.payin.domain.shared.exception.DomainException;

/** Otro proceso guardó la orden primero. */
public final class ConcurrentPayinChangeException extends DomainException {

    public ConcurrentPayinChangeException() {
        super(ErrorCode.CONCURRENT_MODIFICATION, "The pay-in was modified by another operation");
    }
}
