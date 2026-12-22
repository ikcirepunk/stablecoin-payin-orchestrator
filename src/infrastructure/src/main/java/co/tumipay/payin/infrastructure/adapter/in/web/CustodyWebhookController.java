package co.tumipay.payin.infrastructure.adapter.in.web;

import co.tumipay.payin.application.command.custodyevent.ReceiveCustodyEventCommand;
import co.tumipay.payin.application.shared.CommandBus;
import co.tumipay.payin.domain.custody.CustodyEvent;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

@RestController
class CustodyWebhookController {

    private static final Logger log = LoggerFactory.getLogger(CustodyWebhookController.class);
    private static final int MAX_BODY_BYTES = 64 * 1024;

    private final CustodyWebhookVerifier verifier;
    private final CommandBus commands;
    private final JsonMapper json;
    private final Validator validator;

    CustodyWebhookController(
            CustodyWebhookVerifier verifier, CommandBus commands, JsonMapper json, Validator validator) {
        this.verifier = verifier;
        this.commands = commands;
        this.json = json;
        this.validator = validator;
    }

    record Receipt(String eventId, boolean duplicate) {
    }

    /** Lee el cuerpo exacto: la firma se comprueba antes de interpretar el JSON. */
    @PostMapping(path = "/v1/webhooks/custody/{provider}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    ApiResponse<Receipt> receive(
            @PathVariable String provider,
            @RequestHeader(name = "X-Timestamp", required = false) String timestamp,
            @RequestHeader(name = "X-Signature", required = false) String signature,
            HttpServletRequest request) throws IOException {
        byte[] body = readBody(request);
        verifier.verify(provider, timestamp, signature, body);

        CustodyEvent event = parse(body).toEvent(provider);
        boolean isNew = commands.send(new ReceiveCustodyEventCommand(
                event, new String(body, StandardCharsets.UTF_8), MDC.get(CorrelationIdFilter.MDC_KEY)));
        log.atInfo()
                .addKeyValue("event_id", event.eventId())
                .addKeyValue("event_type", event.type())
                .addKeyValue("tx_hash", event.transfer().txHash())
                .addKeyValue("duplicate", !isNew)
                .log("Custody event received");
        return ApiResponse.success(new Receipt(event.eventId(), !isNew));
    }

    private static byte[] readBody(HttpServletRequest request) throws IOException {
        byte[] body = request.getInputStream().readNBytes(MAX_BODY_BYTES + 1);
        if (body.length > MAX_BODY_BYTES) {
            throw new ApiException(ApiError.PAYLOAD_TOO_LARGE, "Request body is too large");
        }
        return body;
    }

    private CustodyEventRequest parse(byte[] body) {
        CustodyEventRequest event = json.readValue(body, CustodyEventRequest.class);
        if (event == null) {
            throw new ApiException(ApiError.MALFORMED_REQUEST, "Request body must be a JSON object");
        }
        Set<ConstraintViolation<CustodyEventRequest>> violations = validator.validate(event);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }
        return event;
    }
}
