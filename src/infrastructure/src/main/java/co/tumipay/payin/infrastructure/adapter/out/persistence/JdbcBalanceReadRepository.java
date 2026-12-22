package co.tumipay.payin.infrastructure.adapter.out.persistence;

import co.tumipay.payin.application.query.getbalance.BalanceReadRepository;
import co.tumipay.payin.domain.asset.AssetCode;
import co.tumipay.payin.domain.merchant.MerchantId;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcBalanceReadRepository implements BalanceReadRepository {

    private final JdbcClient jdbc;

    JdbcBalanceReadRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Suma el ledger en cada consulta. Incluye redes deshabilitadas: dejar de ofrecerlas no borra su saldo. */
    @Override
    public List<NetworkBalance> find(MerchantId merchantId, AssetCode asset) {
        return jdbc.sql("""
                        SELECT an.network_code, an.decimals,
                               coalesce(sum(CASE l.direction WHEN 'CREDIT' THEN l.amount
                                                             WHEN 'DEBIT' THEN -l.amount END), 0) AS units
                          FROM asset_networks an
                          LEFT JOIN ledger_accounts a ON a.asset_network_id = an.id
                               AND a.account_type = 'MERCHANT_BALANCE' AND a.merchant_id = :merchant
                          LEFT JOIN journal_lines l ON l.account_id = a.id
                         WHERE an.asset_code = :asset
                         GROUP BY an.network_code, an.decimals
                         ORDER BY an.network_code
                        """)
                .param("merchant", merchantId.value())
                .param("asset", asset.value())
                .query((row, index) -> new NetworkBalance(
                        row.getString("network_code"), row.getInt("decimals"),
                        row.getBigDecimal("units").toBigIntegerExact()))
                .list();
    }
}
