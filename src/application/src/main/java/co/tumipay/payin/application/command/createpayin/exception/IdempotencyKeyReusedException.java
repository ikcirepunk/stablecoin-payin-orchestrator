package co.tumipay.payin.application.command.createpayin.exception;

import co.tumipay.payin.domain.shared.enums.ErrorCode;
import co.tumipay.payin.domain.shared.exception.DomainException;

public final class IdempotencyKeyReusedException extends DomainException {

    public IdempotencyKeyReusedException() {
        super(ErrorCode.IDEMPOTENCY_KEY_REUSED, "Idempotency-Key was already used with different content");
    }
}
