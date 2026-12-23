package co.tumipay.payin.domain.shared.exception;

import co.tumipay.payin.domain.shared.enums.ErrorCode;

/** Cada error tiene su propia clase. El código permite traducirlo sin que el dominio conozca HTTP. */
public abstract class DomainException extends RuntimeException {

    private final ErrorCode code;

    protected DomainException(ErrorCode code, String message) {
        super(message);
        this.code = code;
    }

    public ErrorCode code() {
        return code;
    }
}
