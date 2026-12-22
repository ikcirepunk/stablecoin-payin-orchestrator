package co.tumipay.payin.infrastructure.adapter.out.persistence;

import co.tumipay.payin.application.query.getpayin.PayinReadRepository;
import co.tumipay.payin.application.query.getpayin.PayinView;
import co.tumipay.payin.application.query.getpayin.PayinView.StatusChangeView;
import co.tumipay.payin.application.query.getpayin.PayinView.TransactionView;
import co.tumipay.payin.domain.merchant.MerchantId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Lectura directa a vistas, sin pasar por el agregado. */
@Repository
class JdbcPayinReadRepository implements PayinReadRepository {

    private final JdbcClient jdbc;

    JdbcPayinReadRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** REPEATABLE_READ: la orden, sus transacciones y su historial corresponden al mismo instante. */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Optional<PayinView> find(MerchantId merchantId, UUID payinId) {
        return jdbc.sql("""
                        SELECT o.*, d.address, an.asset_code, an.network_code, an.decimals
                          FROM payin_orders o
                          JOIN asset_networks an ON an.id = o.asset_network_id
                          LEFT JOIN deposit_addresses d ON d.payin_id = o.id
                         WHERE o.id = :id AND o.merchant_id = :merchant
                        """)
                .param("id", payinId)
                .param("merchant", merchantId.value())
                .query((row, index) -> toView(row, payinId))
                .optional();
    }

    private PayinView toView(ResultSet row, UUID payinId) throws SQLException {
        return new PayinView(
                payinId,
                row.getString("merchant_order_id"),
                row.getString("status"),
                row.getString("status_reason"),
                row.getString("address"),
                row.getString("network_code"),
                row.getString("asset_code"),
                row.getBigDecimal("expected_amount").toPlainString(),
                row.getInt("decimals"),
                row.getInt("required_confirmations"),
                row.getTimestamp("created_at").toInstant(),
                row.getTimestamp("expires_at").toInstant(),
                row.getString("country_code"),
                row.getString("description"),
                metadata(payinId),
                transactions(payinId),
                history(payinId));
    }

    private Map<String, String> metadata(UUID payinId) {
        Map<String, String> metadata = new LinkedHashMap<>();
        jdbc.sql("SELECT key, value FROM payin_order_metadata WHERE payin_id = :id ORDER BY key")
                .param("id", payinId)
                .query(row -> {
                    metadata.put(row.getString("key"), row.getString("value"));
                });
        return metadata;
    }

    private List<TransactionView> transactions(UUID payinId) {
        return jdbc.sql("""
                        SELECT * FROM onchain_transactions
                         WHERE payin_id = :id ORDER BY block_number, tx_hash, log_index
                        """)
                .param("id", payinId)
                .query((row, index) -> new TransactionView(
                        row.getString("tx_hash"), row.getInt("log_index"), row.getString("from_address"),
                        row.getString("to_address"), row.getBigDecimal("amount").toPlainString(),
                        row.getLong("block_number"), row.getInt("confirmations"), row.getString("status"),
                        row.getBoolean("allocated"), row.getTimestamp("last_event_at").toInstant()))
                .list();
    }

    private List<StatusChangeView> history(UUID payinId) {
        return jdbc.sql("""
                        SELECT h.from_status, h.to_status, h.reason, h.occurred_at, t.tx_hash
                          FROM payin_status_history h
                          LEFT JOIN onchain_transactions t ON t.id = h.onchain_transaction_id
                         WHERE h.payin_id = :id ORDER BY h.id
                        """)
                .param("id", payinId)
                .query((row, index) -> new StatusChangeView(
                        row.getString("from_status"), row.getString("to_status"), row.getString("reason"),
                        row.getString("tx_hash"), row.getTimestamp("occurred_at").toInstant()))
                .list();
    }
}
