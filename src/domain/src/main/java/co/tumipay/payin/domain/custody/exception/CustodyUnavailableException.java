package co.tumipay.payin.domain.custody.exception;

public final class CustodyUnavailableException extends RuntimeException {

    public CustodyUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
