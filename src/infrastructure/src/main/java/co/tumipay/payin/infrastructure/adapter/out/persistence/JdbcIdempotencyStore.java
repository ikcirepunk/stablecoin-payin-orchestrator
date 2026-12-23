package co.tumipay.payin.infrastructure.adapter.out.persistence;

import co.tumipay.payin.application.command.createpayin.model.IdempotencyRecord;
import co.tumipay.payin.application.command.createpayin.port.IdempotencyStore;
import co.tumipay.payin.domain.merchant.model.MerchantId;
import co.tumipay.payin.domain.payin.model.PayinId;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@RequiredArgsConstructor
class JdbcIdempotencyStore implements IdempotencyStore {

    private final JdbcClient jdbc;

    /** ON CONFLICT espera a la transacción que tenga la clave: si confirma no inserta; si se revierte, inserta. */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean tryReserve(IdempotencyRecord entry) {
        return jdbc.sql("""
                        INSERT INTO idempotency_keys (merchant_id, idempotency_key, fingerprint, payin_id, created_at)
                        VALUES (:merchant, :key, :fingerprint, :payin, :createdAt)
                        ON CONFLICT (merchant_id, idempotency_key) DO NOTHING
                        """)
                .param("merchant", entry.merchantId().value())
                .param("key", entry.key())
                .param("fingerprint", entry.fingerprint())
                .param("payin", entry.payinId().value())
                .param("createdAt", entry.createdAt().atOffset(ZoneOffset.UTC))
                .update() == 1;
    }

    @Override
    public Optional<IdempotencyRecord> find(MerchantId merchantId, String key) {
        return jdbc.sql("""
                        SELECT fingerprint, payin_id, created_at
                          FROM idempotency_keys
                         WHERE merchant_id = :merchant AND idempotency_key = :key
                        """)
                .param("merchant", merchantId.value())
                .param("key", key)
                .query((row, index) -> new IdempotencyRecord(
                        merchantId, key, row.getString("fingerprint"),
                        new PayinId(row.getObject("payin_id", UUID.class)),
                        row.getTimestamp("created_at").toInstant()))
                .optional();
    }
}
