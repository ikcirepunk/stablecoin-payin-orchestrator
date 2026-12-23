package co.tumipay.payin.infrastructure.adapter.out.persistence;

import co.tumipay.payin.application.command.custodyevent.port.CustodyEventInbox;
import co.tumipay.payin.domain.asset.model.AssetAmount;
import co.tumipay.payin.domain.asset.model.NetworkCode;
import co.tumipay.payin.domain.custody.enums.CustodyEventType;
import co.tumipay.payin.domain.custody.model.CustodyEvent;
import co.tumipay.payin.domain.onchain.model.TransferKey;
import co.tumipay.payin.domain.payin.model.PayinId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@RequiredArgsConstructor
class JdbcCustodyEventInbox implements CustodyEventInbox {

    private static final int MAX_ERROR_LENGTH = 500;

    private final JdbcClient jdbc;

    @Override
    public boolean store(CustodyEvent event, String rawPayload, String correlationId, Instant receivedAt) {
        return jdbc.sql("""
                        INSERT INTO custody_events (
                            id, provider, provider_event_id, event_type, network_code, tx_hash, log_index,
                            from_address, to_address, asset_reference, amount, block_number, confirmations,
                            occurred_at, raw_payload, correlation_id, received_at, next_attempt_at)
                        VALUES (
                            :id, :provider, :eventId, :type, :network, :txHash, :logIndex,
                            :from, :to, :asset, :amount, :block, :confirmations,
                            :occurredAt, CAST(:payload AS jsonb), :correlationId, :receivedAt, :receivedAt)
                        ON CONFLICT (provider, provider_event_id) DO NOTHING
                        """)
                .param("id", UUID.randomUUID())
                .param("provider", event.provider())
                .param("eventId", event.eventId())
                .param("type", event.type().name())
                .param("network", event.network().value())
                .param("txHash", event.transfer().txHash())
                .param("logIndex", event.transfer().logIndex())
                .param("from", event.fromAddress())
                .param("to", event.toAddress())
                .param("asset", event.assetReference())
                .param("amount", new java.math.BigDecimal(event.amount().units()))
                .param("block", event.blockNumber())
                .param("confirmations", event.confirmations())
                .param("occurredAt", event.occurredAt().atOffset(ZoneOffset.UTC))
                .param("payload", rawPayload)
                .param("correlationId", correlationId)
                .param("receivedAt", receivedAt.atOffset(ZoneOffset.UTC))
                .update() == 1;
    }

    /** SKIP LOCKED reparte los eventos entre varias instancias sin que se esperen. */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<ReservedEvent> reserveDue(Instant now, Instant reservedUntil, int limit) {
        return jdbc.sql("""
                        UPDATE custody_events SET next_attempt_at = :until
                         WHERE id IN (
                               SELECT id FROM custody_events
                                WHERE status = 'PENDING' AND next_attempt_at <= :now
                                ORDER BY next_attempt_at, id
                                LIMIT :limit FOR UPDATE SKIP LOCKED)
                        RETURNING id, correlation_id
                        """)
                .param("until", reservedUntil.atOffset(ZoneOffset.UTC))
                .param("now", now.atOffset(ZoneOffset.UTC))
                .param("limit", limit)
                .query((row, index) -> new ReservedEvent(
                        row.getObject("id", UUID.class), row.getString("correlation_id")))
                .list();
    }

    /** SKIP LOCKED: si el mismo mensaje llega dos veces, el segundo no espera ni repite el trabajo. */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<ClaimedEvent> claim(UUID id) {
        return jdbc.sql("SELECT * FROM custody_events WHERE id = :id AND status = 'PENDING' FOR UPDATE SKIP LOCKED")
                .param("id", id)
                .query(JdbcCustodyEventInbox::toClaimedEvent)
                .optional();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void markProcessed(ClaimedEvent event, PayinId payinId, Instant now) {
        jdbc.sql("""
                        UPDATE custody_events e
                           SET status = 'PROCESSED', processed_at = :now, last_error = NULL,
                               onchain_transaction_id = (
                                   SELECT t.id FROM onchain_transactions t
                                    WHERE t.payin_id = :payin AND t.tx_hash = e.tx_hash AND t.log_index = e.log_index)
                         WHERE e.id = :id
                        """)
                .param("now", now.atOffset(ZoneOffset.UTC))
                .param("payin", payinId.value())
                .param("id", event.id())
                .update();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void markUnmatched(ClaimedEvent event, String reason, Instant now) {
        close(event, "UNMATCHED", event.attempts(), reason, now);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void markFailed(ClaimedEvent event, String error, Instant now) {
        close(event, "FAILED", event.attempts() + 1, error, now);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void release(ClaimedEvent event, Instant now) {
        jdbc.sql("UPDATE custody_events SET next_attempt_at = :now WHERE id = :id AND status = 'PENDING'")
                .param("now", now.atOffset(ZoneOffset.UTC))
                .param("id", event.id())
                .update();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void scheduleRetry(ClaimedEvent event, String error, Instant nextAttemptAt) {
        jdbc.sql("""
                        UPDATE custody_events SET attempts = :attempts, last_error = :error, next_attempt_at = :next
                         WHERE id = :id AND status = 'PENDING'
                        """)
                .param("attempts", event.attempts() + 1)
                .param("error", truncate(error))
                .param("next", nextAttemptAt.atOffset(ZoneOffset.UTC))
                .param("id", event.id())
                .update();
    }

    private void close(ClaimedEvent event, String status, int attempts, String error, Instant now) {
        jdbc.sql("""
                        UPDATE custody_events
                           SET status = :status, attempts = :attempts, last_error = :error, processed_at = :now
                         WHERE id = :id AND status = 'PENDING'
                        """)
                .param("status", status)
                .param("attempts", attempts)
                .param("error", truncate(error))
                .param("now", now.atOffset(ZoneOffset.UTC))
                .param("id", event.id())
                .update();
    }

    private static String truncate(String error) {
        return error.length() <= MAX_ERROR_LENGTH ? error : error.substring(0, MAX_ERROR_LENGTH);
    }

    private static ClaimedEvent toClaimedEvent(ResultSet row, int index) throws SQLException {
        CustodyEvent event = new CustodyEvent(
                row.getString("provider"),
                row.getString("provider_event_id"),
                CustodyEventType.valueOf(row.getString("event_type")),
                new TransferKey(
                        new NetworkCode(row.getString("network_code")), row.getString("tx_hash"),
                        row.getInt("log_index")),
                row.getString("from_address"),
                row.getString("to_address"),
                row.getString("asset_reference"),
                new AssetAmount(row.getBigDecimal("amount").toBigIntegerExact()),
                row.getLong("block_number"),
                row.getInt("confirmations"),
                row.getTimestamp("occurred_at").toInstant());
        return new ClaimedEvent(
                row.getObject("id", UUID.class), event, row.getInt("attempts"), row.getString("correlation_id"));
    }
}
