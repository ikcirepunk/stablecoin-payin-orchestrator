package co.tumipay.payin.infrastructure.adapter.in.web;

import static org.springframework.web.reactive.function.server.ServerResponse.created;
import static org.springframework.web.reactive.function.server.ServerResponse.ok;

import co.tumipay.payin.application.command.createpayin.CreatePayinResult;
import co.tumipay.payin.application.query.getpayin.GetPayinQuery;
import co.tumipay.payin.application.query.getpayin.PayinView;
import co.tumipay.payin.domain.merchant.MerchantId;
import co.tumipay.payin.domain.shared.InvalidValueException;
import co.tumipay.payin.infrastructure.bus.ReactiveBus;
import java.net.URI;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

@Component
class PayinHandler {

    private static final Logger log = LoggerFactory.getLogger(PayinHandler.class);
    private static final Pattern IDEMPOTENCY_KEY = Pattern.compile("[A-Za-z0-9_-]{8,128}");

    private final ReactiveBus bus;
    private final RequestBody body;

    PayinHandler(ReactiveBus bus, RequestBody body) {
        this.bus = bus;
        this.body = body;
    }

    /** La orden registrada, tal como la verá el comercio. */
    private record Registered(PayinView payin, boolean replayed) {
    }

    Mono<ServerResponse> create(MerchantId merchant, ServerRequest request) {
        return body.read(request, CreatePayinRequest.class)
                .map(payin -> payin.toCommand(merchant, idempotencyKeyOf(request)))
                .flatMap(bus::send)
                .flatMap(result -> load(merchant, result))
                .doOnNext(registered -> logCreation(merchant, registered))
                .flatMap(PayinHandler::respond);
    }

    Mono<ServerResponse> get(MerchantId merchant, ServerRequest request) {
        return Mono.fromSupplier(() -> payinIdOf(request))
                .flatMap(payinId -> bus.ask(new GetPayinQuery(merchant, payinId)))
                .flatMap(payin -> ok().bodyValue(ApiResponse.success(payin)));
    }

    private Mono<Registered> load(MerchantId merchant, CreatePayinResult result) {
        return bus.ask(new GetPayinQuery(merchant, result.payinId().value()))
                .map(payin -> new Registered(payin, result.replayed()));
    }

    private static Mono<ServerResponse> respond(Registered registered) {
        ServerResponse.BodyBuilder response = registered.replayed()
                ? ok()
                : created(URI.create("/v1/payins/" + registered.payin().payinId()));
        return response.bodyValue(ApiResponse.success(PayinResponse.from(registered.payin())));
    }

    private static String idempotencyKeyOf(ServerRequest request) {
        return Optional.ofNullable(request.headers().firstHeader("Idempotency-Key"))
                .filter(IDEMPOTENCY_KEY.asMatchPredicate())
                .orElseThrow(() -> new ApiException(
                        ApiError.INVALID_IDEMPOTENCY_KEY,
                        "Idempotency-Key is required: 8 to 128 letters, digits, hyphens or underscores"));
    }

    private static UUID payinIdOf(ServerRequest request) {
        try {
            return UUID.fromString(request.pathVariable("payin_id"));
        } catch (IllegalArgumentException e) {
            throw new InvalidValueException("payin_id", "has an invalid format");
        }
    }

    private static void logCreation(MerchantId merchant, Registered registered) {
        log.atInfo()
                .addKeyValue("payin_id", registered.payin().payinId())
                .addKeyValue("merchant_id", merchant.value())
                .addKeyValue("status", registered.payin().status())
                .addKeyValue("replayed", registered.replayed())
                .log("Pay-in creation handled");
    }
}
