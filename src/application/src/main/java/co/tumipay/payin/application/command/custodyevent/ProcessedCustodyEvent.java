package co.tumipay.payin.application.command.custodyevent;

import co.tumipay.payin.application.command.custodyevent.port.CustodyEventInbox.ClaimedEvent;
import co.tumipay.payin.domain.payin.model.PayinId;

/** {@code payinId} y {@code detail} pueden ser nulos. */
public record ProcessedCustodyEvent(
        String eventId, String correlationId, String txHash, PayinId payinId, Outcome outcome, String detail) {

    public enum Outcome {
        APPLIED,
        /** No corresponde a ninguna orden conocida. */
        UNMATCHED,
        /** Otro proceso cambió la orden al mismo tiempo; el evento sigue pendiente. */
        CONTENDED,
        RETRY_SCHEDULED,
        FAILED
    }

    static ProcessedCustodyEvent of(ClaimedEvent claimed, PayinId payinId, Outcome outcome, String detail) {
        return new ProcessedCustodyEvent(
                claimed.event().eventId(), claimed.correlationId(), claimed.event().transfer().txHash(), payinId,
                outcome, detail);
    }
}
