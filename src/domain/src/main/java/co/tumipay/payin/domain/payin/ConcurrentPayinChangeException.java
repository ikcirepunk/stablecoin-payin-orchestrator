package co.tumipay.payin.domain.payin;

import co.tumipay.payin.domain.shared.DomainException;
import co.tumipay.payin.domain.shared.ErrorCode;

/** Otro proceso guardó la orden primero. */
public final class ConcurrentPayinChangeException extends DomainException {

    public ConcurrentPayinChangeException() {
        super(ErrorCode.CONCURRENT_MODIFICATION, "The pay-in was modified by another operation");
    }
}
