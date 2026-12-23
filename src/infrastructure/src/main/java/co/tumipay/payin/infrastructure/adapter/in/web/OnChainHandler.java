package co.tumipay.payin.infrastructure.adapter.in.web;

import static org.springframework.web.reactive.function.server.ServerResponse.ok;

import co.tumipay.payin.application.query.getonchaintransaction.GetOnChainTransactionQuery;
import co.tumipay.payin.domain.asset.model.NetworkCode;
import co.tumipay.payin.domain.merchant.model.MerchantId;
import co.tumipay.payin.infrastructure.bus.ReactiveBus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

@Component
@RequiredArgsConstructor
class OnChainHandler {

    private final ReactiveBus bus;

    /** El dato es público en la red; la clave solo evita que cualquiera use nuestro nodo. */
    Mono<ServerResponse> get(MerchantId merchant, ServerRequest request) {
        return Mono.fromSupplier(() -> new GetOnChainTransactionQuery(
                        new NetworkCode(request.pathVariable("network")), request.pathVariable("tx_hash")))
                .flatMap(bus::ask)
                .flatMap(transaction -> ok().bodyValue(ApiResponse.success(transaction)));
    }
}
