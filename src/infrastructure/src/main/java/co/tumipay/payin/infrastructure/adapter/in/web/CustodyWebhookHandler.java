package co.tumipay.payin.infrastructure.adapter.in.web;

import static org.springframework.web.reactive.function.server.ServerResponse.accepted;

import co.tumipay.payin.application.command.custodyevent.ReceiveCustodyEventCommand;
import co.tumipay.payin.domain.custody.CustodyEvent;
import co.tumipay.payin.infrastructure.bus.ReactiveBus;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

@Component
class CustodyWebhookHandler {

    private static final Logger log = LoggerFactory.getLogger(CustodyWebhookHandler.class);
    private static final int MAX_BODY_BYTES = 64 * 1024;

    private final CustodyWebhookVerifier verifier;
    private final ReactiveBus bus;
    private final RequestBody body;

    CustodyWebhookHandler(CustodyWebhookVerifier verifier, ReactiveBus bus, RequestBody body) {
        this.verifier = verifier;
        this.bus = bus;
        this.body = body;
    }

    record Receipt(String eventId, boolean duplicate) {
    }

    /** Trabaja con el cuerpo exacto: la firma se comprueba antes de interpretar el JSON. */
    Mono<ServerResponse> receive(ServerRequest request) {
        return body.readBytes(request, MAX_BODY_BYTES)
                .doOnNext(content -> verifier.verify(request, content))
                .flatMap(content -> store(content, request))
                .flatMap(receipt -> accepted().bodyValue(ApiResponse.success(receipt)));
    }

    private Mono<Receipt> store(byte[] content, ServerRequest request) {
        CustodyEvent event = body.parse(content, CustodyEventRequest.class).toEvent(request.pathVariable("provider"));
        String rawPayload = new String(content, StandardCharsets.UTF_8);
        return bus.send(new ReceiveCustodyEventCommand(event, rawPayload, CorrelationIdFilter.correlationIdOf(request)))
                .map(isNew -> new Receipt(event.eventId(), !isNew))
                .doOnNext(receipt -> logReception(event, receipt));
    }

    private static void logReception(CustodyEvent event, Receipt receipt) {
        log.atInfo()
                .addKeyValue("event_id", event.eventId())
                .addKeyValue("event_type", event.type())
                .addKeyValue("tx_hash", event.transfer().txHash())
                .addKeyValue("duplicate", receipt.duplicate())
                .log("Custody event received");
    }
}
