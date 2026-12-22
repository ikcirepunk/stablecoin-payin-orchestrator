package co.tumipay.payin.infrastructure.adapter.out.persistence;

import co.tumipay.payin.domain.asset.AddressFormat;
import co.tumipay.payin.domain.asset.AssetCode;
import co.tumipay.payin.domain.asset.AssetNetwork;
import co.tumipay.payin.domain.asset.AssetNetworkKey;
import co.tumipay.payin.domain.asset.AssetNetworkRepository;
import co.tumipay.payin.domain.asset.NetworkCode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcAssetNetworkRepository implements AssetNetworkRepository {

    private static final String SELECT = """
            SELECT an.asset_code, an.network_code, an.token_contract, an.decimals,
                   n.required_confirmations, n.address_format
              FROM asset_networks an
              JOIN networks n ON n.code = an.network_code
            """;

    private final JdbcClient jdbc;

    JdbcAssetNetworkRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<AssetNetwork> findEnabled(AssetNetworkKey key) {
        return jdbc.sql(SELECT + "WHERE an.network_code = :network AND an.asset_code = :asset AND an.enabled")
                .param("network", key.network().value())
                .param("asset", key.asset().value())
                .query(JdbcAssetNetworkRepository::toDomain)
                .optional();
    }

    /** Las direcciones EVM no distinguen mayúsculas; las de Stellar sí. */
    @Override
    public Optional<AssetNetwork> findByReference(NetworkCode network, String assetReference) {
        return jdbc.sql(SELECT + """
                        WHERE an.network_code = :network
                          AND (an.asset_code = :reference
                               OR an.token_contract = :reference
                               OR (n.address_format = 'EVM' AND an.token_contract = lower(:reference)))
                        """)
                .param("network", network.value())
                .param("reference", assetReference)
                .query(JdbcAssetNetworkRepository::toDomain)
                .optional();
    }

    private static AssetNetwork toDomain(ResultSet row, int index) throws SQLException {
        return new AssetNetwork(
                new AssetNetworkKey(
                        new AssetCode(row.getString("asset_code")), new NetworkCode(row.getString("network_code"))),
                row.getString("token_contract"),
                row.getInt("decimals"),
                row.getInt("required_confirmations"),
                AddressFormat.valueOf(row.getString("address_format")));
    }
}
