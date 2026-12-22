package co.tumipay.payin.infrastructure.adapter.in.web;

import static org.springframework.web.reactive.function.server.RequestPredicates.path;
import static org.springframework.web.reactive.function.server.RouterFunctions.route;

import java.util.stream.Stream;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.server.RequestPredicate;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

/** El índice del API: cada ruta, quién puede usarla y quién la atiende. */
@Configuration(proxyBeanMethods = false)
class ApiRoutes {

    private static final String PAYINS = "/v1/payins";
    private static final String PAYIN = "/v1/payins/{payin_id}";
    private static final String BALANCE = "/v1/balances/{asset}";
    private static final String ONCHAIN_TRANSACTION = "/v1/onchain/{network}/transactions/{tx_hash}";
    private static final String CUSTODY_EVENTS = "/v1/webhooks/custody/{provider}";

    @Bean
    RouterFunction<ServerResponse> api(
            MerchantAccess merchant, PayinHandler payins, BalanceHandler balances, OnChainHandler onChain,
            CustodyWebhookHandler custody) {
        return route()
                .POST(PAYINS, merchant.only(payins::create))
                .GET(PAYIN, merchant.only(payins::get))
                .GET(BALANCE, merchant.only(balances::get))
                .GET(ONCHAIN_TRANSACTION, merchant.only(onChain::get))
                .POST(CUSTODY_EVENTS, custody::receive)
                .route(anyOf(PAYINS, PAYIN, BALANCE, ONCHAIN_TRANSACTION, CUSTODY_EVENTS), request -> methodNotAllowed())
                .build();
    }

    /** Va al final: si la ruta existe y ninguna anterior la atendió, lo que no corresponde es el método. */
    private static RequestPredicate anyOf(String... paths) {
        return Stream.of(paths).map(pattern -> path(pattern)).reduce(RequestPredicate::or).orElseThrow();
    }

    private static Mono<ServerResponse> methodNotAllowed() {
        return Mono.error(new ApiException(ApiError.METHOD_NOT_ALLOWED, "Method not allowed"));
    }
}
