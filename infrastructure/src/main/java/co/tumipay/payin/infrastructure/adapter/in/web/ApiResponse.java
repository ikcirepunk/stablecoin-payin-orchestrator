package co.tumipay.payin.infrastructure.adapter.in.web;

public record ApiResponse<T>(String code, String message, T data) {

    static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>("000", "Successful operation", data);
    }
}
