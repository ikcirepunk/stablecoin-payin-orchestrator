package co.tumipay.payin.infrastructure.adapter.in.web;

import co.tumipay.payin.domain.merchant.MerchantId;
import co.tumipay.payin.domain.merchant.MerchantRepository;
import co.tumipay.payin.infrastructure.reactive.Blocking;
import co.tumipay.payin.infrastructure.security.ApiKeyHasher;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.HandlerFunction;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

/**
 * Convierte una función que necesita un comercio en una ruta que exige su clave. Como el comercio es un
 * parámetro, olvidar la autenticación no compila. Se verifica antes de leer el cuerpo.
 */
@Component
class MerchantAccess {

    private static final String HEADER = "X-Api-Key";

    private final MerchantRepository merchants;

    MerchantAccess(MerchantRepository merchants) {
        this.merchants = merchants;
    }

    HandlerFunction<ServerResponse> only(BiFunction<MerchantId, ServerRequest, Mono<ServerResponse>> handler) {
        return request -> merchantOf(request).flatMap(merchant -> handler.apply(merchant, request));
    }

    private Mono<MerchantId> merchantOf(ServerRequest request) {
        return Mono.justOrEmpty(request.headers().firstHeader(HEADER))
                .filter(Predicate.not(String::isBlank))
                .map(ApiKeyHasher::hash)
                .flatMap(hash -> Blocking.call(() -> merchants.findActiveByApiKeyHash(hash)))
                .flatMap(Mono::justOrEmpty)
                .switchIfEmpty(Mono.error(
                        () -> new ApiException(ApiError.UNAUTHORIZED, "Missing or invalid API key")));
    }
}
