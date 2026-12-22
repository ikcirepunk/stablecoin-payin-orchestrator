package co.tumipay.payin.infrastructure.adapter.in.web;

import static org.springframework.web.reactive.function.server.ServerResponse.ok;

import co.tumipay.payin.application.query.getonchaintransaction.GetOnChainTransactionQuery;
import co.tumipay.payin.domain.asset.NetworkCode;
import co.tumipay.payin.domain.merchant.MerchantId;
import co.tumipay.payin.infrastructure.bus.ReactiveBus;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

@Component
class OnChainHandler {

    private final ReactiveBus bus;

    OnChainHandler(ReactiveBus bus) {
        this.bus = bus;
    }

    /** El dato es público en la red; la clave solo evita que cualquiera use nuestro nodo. */
    Mono<ServerResponse> get(MerchantId merchant, ServerRequest request) {
        return Mono.fromSupplier(() -> new GetOnChainTransactionQuery(
                        new NetworkCode(request.pathVariable("network")), request.pathVariable("tx_hash")))
                .flatMap(bus::ask)
                .flatMap(transaction -> ok().bodyValue(ApiResponse.success(transaction)));
    }
}
