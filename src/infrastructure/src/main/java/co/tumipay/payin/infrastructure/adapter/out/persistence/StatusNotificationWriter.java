package co.tumipay.payin.infrastructure.adapter.out.persistence;

import co.tumipay.payin.domain.payin.PayinOrder;
import co.tumipay.payin.domain.payin.StatusChange;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Convierte un cambio de estado en una notificación pendiente. Lo llama el repositorio al guardar el historial,
 * así que ningún caso de uso puede cambiar un estado y olvidar el aviso.
 */
@Component
class StatusNotificationWriter {

    private static final String EVENT_TYPE = "payin.status_changed";

    private final JdbcClient jdbc;
    private final JsonMapper json;

    StatusNotificationWriter(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /** Sin datos del pagador: el comercio ya los tiene y viajarían fuera del servicio en cada aviso. */
    record Payload(
            UUID eventId, String eventType, long sequence, UUID payinId, String merchantOrderId,
            String previousStatus, String status, String statusReason, String asset, String network,
            String expectedAmount, String txHash, Instant occurredAt) {
    }

    @Transactional(propagation = Propagation.MANDATORY)
    void write(PayinOrder order, StatusChange change) {
        UUID id = UUID.randomUUID();
        Payload payload = new Payload(
                id, EVENT_TYPE, positionInHistory(order), order.id().value(), order.details().merchantOrderId(),
                change.from().name(), change.to().name(), change.reason() == null ? null : change.reason().name(),
                order.details().assetNetwork().asset().value(), order.details().assetNetwork().network().value(),
                order.details().expectedAmount().units().toString(),
                change.transfer() == null ? null : change.transfer().txHash(), change.occurredAt());
        jdbc.sql("""
                        INSERT INTO outbox_messages (id, payin_id, event_type, payload, created_at, next_attempt_at)
                        VALUES (:id, :payin, :type, CAST(:payload AS jsonb), :at, :at)
                        """)
                .param("id", id)
                .param("payin", order.id().value())
                .param("type", EVENT_TYPE)
                .param("payload", json.writeValueAsString(payload))
                .param("at", change.occurredAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    /** Posición dentro de la orden y no el id de la tabla, que revelaría el volumen de los demás comercios. */
    private long positionInHistory(PayinOrder order) {
        return jdbc.sql("SELECT count(*) FROM payin_status_history WHERE payin_id = :id")
                .param("id", order.id().value()).query(Long.class).single();
    }
}
