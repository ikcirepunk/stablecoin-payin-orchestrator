package co.tumipay.payin.application.command.custodyevent.port;

import co.tumipay.payin.domain.custody.model.CustodyEvent;
import co.tumipay.payin.domain.payin.model.PayinId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CustodyEventInbox {

    /** @return false si el proveedor ya había enviado un evento con ese identificador */
    boolean store(CustodyEvent event, String rawPayload, String correlationId, Instant receivedAt);

    /** Aparta eventos pendientes para que nadie más los publique antes de {@code reservedUntil}. */
    List<ReservedEvent> reserveDue(Instant now, Instant reservedUntil, int limit);

    /** Toma el evento si sigue pendiente y lo mantiene bloqueado hasta el fin de la transacción actual. */
    Optional<ClaimedEvent> claim(UUID id);

    void markProcessed(ClaimedEvent event, PayinId payinId, Instant now);

    void markUnmatched(ClaimedEvent event, String reason, Instant now);

    /** Lo devuelve a la cola cuanto antes, sin contarlo como un intento fallido. */
    void release(ClaimedEvent event, Instant now);

    void scheduleRetry(ClaimedEvent event, String error, Instant nextAttemptAt);

    void markFailed(ClaimedEvent event, String error, Instant now);

    record ReservedEvent(UUID id, String correlationId) {
    }

    /** @param attempts intentos fallidos anteriores */
    record ClaimedEvent(UUID id, CustodyEvent event, int attempts, String correlationId) {
    }
}
