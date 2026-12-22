package co.tumipay.payin.domain.custody;

public final class CustodyRejectedException extends RuntimeException {

    public CustodyRejectedException(String message) {
        super(message);
    }
}
