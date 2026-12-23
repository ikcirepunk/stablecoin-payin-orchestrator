package co.tumipay.payin.infrastructure.adapter.in.web;

import static org.springframework.web.reactive.function.server.ServerResponse.ok;

import co.tumipay.payin.application.query.getbalance.GetBalanceQuery;
import co.tumipay.payin.domain.asset.model.AssetCode;
import co.tumipay.payin.domain.merchant.model.MerchantId;
import co.tumipay.payin.infrastructure.bus.ReactiveBus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

@Component
@RequiredArgsConstructor
class BalanceHandler {

    private final ReactiveBus bus;

    Mono<ServerResponse> get(MerchantId merchant, ServerRequest request) {
        return Mono.fromSupplier(() -> new AssetCode(request.pathVariable("asset")))
                .flatMap(asset -> bus.ask(new GetBalanceQuery(merchant, asset)))
                .flatMap(balance -> ok().bodyValue(ApiResponse.success(balance)));
    }
}
