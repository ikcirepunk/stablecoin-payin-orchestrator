package co.tumipay.payin.infrastructure.adapter.in.web;

import co.tumipay.payin.domain.shared.DomainException;
import co.tumipay.payin.domain.shared.InvalidValueException;
import co.tumipay.payin.infrastructure.reactive.CorrelationId;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.buffer.DataBufferLimitException;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebExceptionHandler;
import reactor.core.publisher.Mono;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** Traduce cualquier error al sobre del API. Se ejecuta antes que el manejador predeterminado de Spring Boot. */
@Component
@Order(-2)
class ApiErrorHandler implements WebExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiErrorHandler.class);

    private final JsonMapper json;

    ApiErrorHandler(JsonMapper json) {
        this.json = json;
    }

    record FieldProblem(String field, String message) {
    }

    record ErrorDetails(List<FieldProblem> errors) {
    }

    private record Problem(ApiError error, String message, ErrorDetails details) {

        static Problem of(ApiError error, String message) {
            return new Problem(error, message, null);
        }

        static Problem inFields(List<FieldProblem> problems) {
            return new Problem(ApiError.INVALID_FIELDS, "Invalid request fields", new ErrorDetails(problems));
        }
    }

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable error) {
        if (exchange.getResponse().isCommitted()) {
            return Mono.error(error);
        }
        Problem problem = problemOf(error);
        if (problem.error() == ApiError.INTERNAL_ERROR) {
            log.atError()
                    .addKeyValue(CorrelationId.KEY, CorrelationIdFilter.correlationIdOf(exchange))
                    .setCause(error)
                    .log("Unexpected error");
        }
        return write(problem, exchange.getResponse());
    }

    /** Un cuerpo ilegible no se registra ni se devuelve: puede contener datos personales. */
    private static Problem problemOf(Throwable error) {
        return switch (error) {
            case ApiException e -> Problem.of(e.error(), e.getMessage());
            case InvalidValueException e -> Problem.inFields(List.of(problemIn(e)));
            case DomainException e when ApiError.of(e.code()) != ApiError.INTERNAL_ERROR ->
                    Problem.of(ApiError.of(e.code()), e.getMessage());
            case ConstraintViolationException e -> Problem.inFields(problemsIn(e));
            case JacksonException e -> malformed();
            case DataBufferLimitException e -> tooLarge();
            case InvalidMediaTypeException e -> unsupportedMediaType();
            case ResponseStatusException e -> problemOf(e);
            default -> unexpected();
        };
    }

    private static Problem problemOf(ResponseStatusException e) {
        return switch (e.getStatusCode().value()) {
            case 400 -> malformed();
            case 404 -> Problem.of(ApiError.RESOURCE_NOT_FOUND, "Resource not found");
            case 405 -> Problem.of(ApiError.METHOD_NOT_ALLOWED, "Method not allowed");
            case 413 -> tooLarge();
            case 415 -> unsupportedMediaType();
            default -> unexpected();
        };
    }

    private static Problem malformed() {
        return Problem.of(
                ApiError.MALFORMED_REQUEST, "Request body is not valid JSON or has a value of the wrong type");
    }

    private static Problem tooLarge() {
        return Problem.of(ApiError.PAYLOAD_TOO_LARGE, "Request body is too large");
    }

    private static Problem unsupportedMediaType() {
        return Problem.of(ApiError.UNSUPPORTED_MEDIA_TYPE, "Content-Type must be application/json");
    }

    private static Problem unexpected() {
        return Problem.of(ApiError.INTERNAL_ERROR, "Unexpected error");
    }

    private static FieldProblem problemIn(InvalidValueException e) {
        return new FieldProblem(e.field(), e.getMessage().substring(e.field().length()).strip());
    }

    private static List<FieldProblem> problemsIn(ConstraintViolationException e) {
        return e.getConstraintViolations().stream()
                .map(violation -> new FieldProblem(fieldOf(violation), violation.getMessage()))
                .distinct()
                .sorted(Comparator.comparing(FieldProblem::field))
                .toList();
    }

    /** Sin el índice de un mapa, porque es una clave escrita por el cliente. */
    private static String fieldOf(ConstraintViolation<?> violation) {
        return violation.getPropertyPath().toString()
                .replaceFirst("[<\\[].*", "")
                .replaceAll("([a-z0-9])([A-Z])", "$1_$2")
                .toLowerCase(Locale.ROOT);
    }

    private Mono<Void> write(Problem problem, ServerHttpResponse response) {
        response.setStatusCode(problem.error().status());
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        ApiResponse<ErrorDetails> body =
                new ApiResponse<>(problem.error().code(), problem.message(), problem.details());
        return response.writeWith(Mono.fromSupplier(
                () -> response.bufferFactory().wrap(json.writeValueAsBytes(body))));
    }
}
