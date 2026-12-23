package co.tumipay.payin.infrastructure.demo;

import co.tumipay.payin.application.query.getbalance.GetBalanceQuery;
import co.tumipay.payin.application.shared.QueryBus;
import co.tumipay.payin.domain.asset.model.AssetCode;
import co.tumipay.payin.infrastructure.demo.DemoSnapshot.Movement;
import java.time.OffsetDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Profile("local")
@RequiredArgsConstructor
class DemoSnapshots {

    private static final AssetCode ASSET = new AssetCode("USDC");

    private final QueryBus queries;
    private final JdbcClient jdbc;

    /** Las dos lecturas ven el mismo instante: el saldo siempre coincide con los movimientos. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public DemoSnapshot current() {
        return new DemoSnapshot(queries.ask(new GetBalanceQuery(DemoMerchant.ID, ASSET)), movements());
    }

    /** CREATED y CONFIRMED se omiten: duran un instante y la orden ya avanzó al estado siguiente. */
    private List<Movement> movements() {
        return jdbc.sql("""
                        SELECT h.id, o.merchant_order_id, h.to_status, h.reason, h.occurred_at, n.decimals,
                               coalesce(t.amount, o.expected_amount) AS amount
                          FROM payin_status_history h
                          JOIN payin_orders o ON o.id = h.payin_id
                          JOIN asset_networks n ON n.id = o.asset_network_id
                          LEFT JOIN onchain_transactions t ON t.id = h.onchain_transaction_id
                         WHERE o.merchant_id = :merchant AND n.asset_code = :asset
                           AND h.to_status NOT IN ('CREATED', 'CONFIRMED')
                         ORDER BY h.id DESC LIMIT 60
                        """)
                .param("merchant", DemoMerchant.ID.value())
                .param("asset", ASSET.value())
                .query((row, index) -> new Movement(
                        row.getLong("id"), row.getString("merchant_order_id"), row.getString("to_status"),
                        row.getString("reason"), row.getBigDecimal("amount").toBigInteger().toString(),
                        row.getInt("decimals"), row.getObject("occurred_at", OffsetDateTime.class).toInstant()))
                .list();
    }
}
