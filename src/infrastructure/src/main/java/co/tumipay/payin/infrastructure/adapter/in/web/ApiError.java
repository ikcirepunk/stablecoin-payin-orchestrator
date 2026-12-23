package co.tumipay.payin.infrastructure.adapter.in.web;

import co.tumipay.payin.domain.shared.enums.ErrorCode;
import org.springframework.http.HttpStatus;

/** Diccionario de errores del API. Debe coincidir con docs/api/openapi.yaml. */
enum ApiError {
    INVALID_FIELDS("100", HttpStatus.BAD_REQUEST),
    MALFORMED_REQUEST("101", HttpStatus.BAD_REQUEST),
    INVALID_IDEMPOTENCY_KEY("102", HttpStatus.BAD_REQUEST),
    METHOD_NOT_ALLOWED("104", HttpStatus.METHOD_NOT_ALLOWED),
    UNSUPPORTED_MEDIA_TYPE("105", HttpStatus.UNSUPPORTED_MEDIA_TYPE),
    PAYLOAD_TOO_LARGE("106", HttpStatus.CONTENT_TOO_LARGE),
    UNAUTHORIZED("200", HttpStatus.UNAUTHORIZED),
    INVALID_SIGNATURE("201", HttpStatus.UNAUTHORIZED),
    PAYIN_NOT_FOUND("300", HttpStatus.NOT_FOUND),
    RESOURCE_NOT_FOUND("301", HttpStatus.NOT_FOUND),
    ASSET_NOT_FOUND("302", HttpStatus.NOT_FOUND),
    NETWORK_NOT_READABLE("303", HttpStatus.NOT_FOUND),
    ONCHAIN_TRANSACTION_NOT_FOUND("304", HttpStatus.NOT_FOUND),
    DUPLICATE_MERCHANT_ORDER("400", HttpStatus.CONFLICT),
    IDEMPOTENCY_KEY_REUSED("401", HttpStatus.UNPROCESSABLE_CONTENT),
    CONCURRENT_MODIFICATION("402", HttpStatus.CONFLICT),
    INVALID_STATE_TRANSITION("403", HttpStatus.CONFLICT),
    UNSUPPORTED_ASSET_NETWORK("410", HttpStatus.UNPROCESSABLE_CONTENT),
    INTERNAL_ERROR("900", HttpStatus.INTERNAL_SERVER_ERROR),
    BLOCKCHAIN_UNAVAILABLE("910", HttpStatus.SERVICE_UNAVAILABLE);

    private final String code;
    private final HttpStatus status;

    ApiError(String code, HttpStatus status) {
        this.code = code;
        this.status = status;
    }

    String code() {
        return code;
    }

    HttpStatus status() {
        return status;
    }

    static ApiError of(ErrorCode code) {
        return switch (code) {
            case INVALID_VALUE -> INVALID_FIELDS;
            case UNSUPPORTED_ASSET_NETWORK -> UNSUPPORTED_ASSET_NETWORK;
            case DUPLICATE_MERCHANT_ORDER -> DUPLICATE_MERCHANT_ORDER;
            case IDEMPOTENCY_KEY_REUSED -> IDEMPOTENCY_KEY_REUSED;
            case CONCURRENT_MODIFICATION -> CONCURRENT_MODIFICATION;
            case INVALID_STATE_TRANSITION -> INVALID_STATE_TRANSITION;
            case PAYIN_NOT_FOUND -> PAYIN_NOT_FOUND;
            case ASSET_NOT_FOUND -> ASSET_NOT_FOUND;
            case NETWORK_NOT_READABLE -> NETWORK_NOT_READABLE;
            case ONCHAIN_TRANSACTION_NOT_FOUND -> ONCHAIN_TRANSACTION_NOT_FOUND;
            case BLOCKCHAIN_UNAVAILABLE -> BLOCKCHAIN_UNAVAILABLE;
            case UNBALANCED_ENTRY -> INTERNAL_ERROR;
        };
    }
}
