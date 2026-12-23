package co.tumipay.payin.domain.custody.exception;

public final class CustodyRejectedException extends RuntimeException {

    public CustodyRejectedException(String message) {
        super(message);
    }
}
