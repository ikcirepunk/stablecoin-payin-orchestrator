package co.tumipay.payin.infrastructure.adapter.in.web;

final class ApiException extends RuntimeException {

    private final transient ApiError error;

    ApiException(ApiError error, String message) {
        super(message);
        this.error = error;
    }

    ApiError error() {
        return error;
    }
}
