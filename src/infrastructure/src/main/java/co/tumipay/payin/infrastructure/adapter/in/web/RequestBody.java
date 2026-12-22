package co.tumipay.payin.infrastructure.adapter.in.web;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.util.Optional;
import java.util.Set;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.ServerRequest;
import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;

/** Lee el cuerpo y solo entrega objetos que ya pasaron la validación. */
@Component
class RequestBody {

    private final JsonMapper json;
    private final Validator validator;

    RequestBody(JsonMapper json, Validator validator) {
        this.json = json;
        this.validator = validator;
    }

    <T> Mono<T> read(ServerRequest request, Class<T> type) {
        return request.bodyToMono(type)
                .switchIfEmpty(Mono.error(RequestBody::missing))
                .map(this::requireValid);
    }

    Mono<byte[]> readBytes(ServerRequest request, int maxBytes) {
        return Mono.fromRunnable(() -> requireJson(request))
                .then(DataBufferUtils.join(request.bodyToFlux(DataBuffer.class), maxBytes))
                .map(RequestBody::toBytes)
                .defaultIfEmpty(new byte[0]);
    }

    <T> T parse(byte[] content, Class<T> type) {
        return Optional.ofNullable(json.readValue(content, type))
                .map(this::requireValid)
                .orElseThrow(RequestBody::missing);
    }

    private <T> T requireValid(T value) {
        Set<ConstraintViolation<T>> violations = validator.validate(value);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }
        return value;
    }

    private static void requireJson(ServerRequest request) {
        request.headers().contentType()
                .filter(MediaType.APPLICATION_JSON::isCompatibleWith)
                .orElseThrow(() -> new ApiException(
                        ApiError.UNSUPPORTED_MEDIA_TYPE, "Content-Type must be application/json"));
    }

    private static byte[] toBytes(DataBuffer buffer) {
        byte[] bytes = new byte[buffer.readableByteCount()];
        buffer.read(bytes);
        DataBufferUtils.release(buffer);
        return bytes;
    }

    private static ApiException missing() {
        return new ApiException(ApiError.MALFORMED_REQUEST, "Request body must be a JSON object");
    }
}
