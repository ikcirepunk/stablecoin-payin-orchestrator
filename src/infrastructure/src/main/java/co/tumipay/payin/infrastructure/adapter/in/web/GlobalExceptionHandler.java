package co.tumipay.payin.infrastructure.adapter.in.web;

import co.tumipay.payin.domain.shared.DomainException;
import co.tumipay.payin.domain.shared.InvalidValueException;
import jakarta.validation.ConstraintViolationException;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import tools.jackson.core.JacksonException;

@RestControllerAdvice
class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    record FieldProblem(String field, String message) {
    }

    record ErrorDetails(List<FieldProblem> errors) {
    }

    @ExceptionHandler
    ResponseEntity<ApiResponse<ErrorDetails>> onInvalidBody(MethodArgumentNotValidException e) {
        return invalidFields(e.getBindingResult().getFieldErrors().stream()
                .map(error -> new FieldProblem(toSnakeCase(error.getField()), error.getDefaultMessage()))
                .distinct()
                .toList());
    }

    @ExceptionHandler
    ResponseEntity<ApiResponse<ErrorDetails>> onInvalidObject(ConstraintViolationException e) {
        return invalidFields(e.getConstraintViolations().stream()
                .map(violation -> new FieldProblem(
                        toSnakeCase(violation.getPropertyPath().toString()), violation.getMessage()))
                .sorted(Comparator.comparing(FieldProblem::field))
                .toList());
    }

    @ExceptionHandler
    ResponseEntity<ApiResponse<ErrorDetails>> onInvalidParameter(MethodArgumentTypeMismatchException e) {
        return invalidFields(List.of(new FieldProblem(toSnakeCase(e.getName()), "has an invalid format")));
    }

    @ExceptionHandler
    ResponseEntity<ApiResponse<ErrorDetails>> onDomainError(DomainException e) {
        if (e instanceof InvalidValueException invalid) {
            String problem = invalid.getMessage().substring(invalid.field().length()).strip();
            return invalidFields(List.of(new FieldProblem(invalid.field(), problem)));
        }
        ApiError error = ApiError.of(e.code());
        return error == ApiError.INTERNAL_ERROR ? onUnexpected(e) : respond(error, e.getMessage(), null);
    }

    @ExceptionHandler
    ResponseEntity<ApiResponse<ErrorDetails>> onApiError(ApiException e) {
        return respond(e.error(), e.getMessage(), null);
    }

    /** No se registra ni devuelve la causa: puede contener fragmentos del cuerpo con datos personales. */
    @ExceptionHandler({HttpMessageNotReadableException.class, JacksonException.class})
    ResponseEntity<ApiResponse<ErrorDetails>> onUnreadableBody(RuntimeException e) {
        return respond(ApiError.MALFORMED_REQUEST, "Request body is not valid JSON or has a value of the wrong type", null);
    }

    @ExceptionHandler
    ResponseEntity<ApiResponse<ErrorDetails>> onMethodNotAllowed(HttpRequestMethodNotSupportedException e) {
        return respond(ApiError.METHOD_NOT_ALLOWED, "Method not allowed", null);
    }

    @ExceptionHandler
    ResponseEntity<ApiResponse<ErrorDetails>> onUnsupportedMediaType(HttpMediaTypeNotSupportedException e) {
        return respond(ApiError.UNSUPPORTED_MEDIA_TYPE, "Content-Type must be application/json", null);
    }

    @ExceptionHandler
    ResponseEntity<ApiResponse<ErrorDetails>> onUnknownResource(NoResourceFoundException e) {
        return respond(ApiError.RESOURCE_NOT_FOUND, "Resource not found", null);
    }

    @ExceptionHandler
    ResponseEntity<ApiResponse<ErrorDetails>> onUnexpected(Exception e) {
        log.error("Unexpected error", e);
        return respond(ApiError.INTERNAL_ERROR, "Unexpected error", null);
    }

    private static ResponseEntity<ApiResponse<ErrorDetails>> invalidFields(List<FieldProblem> problems) {
        return respond(ApiError.INVALID_FIELDS, "Invalid request fields", new ErrorDetails(problems));
    }

    private static ResponseEntity<ApiResponse<ErrorDetails>> respond(
            ApiError error, String message, ErrorDetails details) {
        return ResponseEntity.status(error.status()).body(new ApiResponse<>(error.code(), message, details));
    }

    private static String toSnakeCase(String property) {
        return property.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
    }
}
