package co.tumipay.payin.infrastructure.adapter.out.persistence;

import co.tumipay.payin.domain.asset.AddressFormat;
import co.tumipay.payin.domain.asset.AssetNetwork;
import co.tumipay.payin.domain.asset.AssetNetworkKey;
import co.tumipay.payin.domain.asset.AssetNetworkRepository;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcAssetNetworkRepository implements AssetNetworkRepository {

    private final JdbcClient jdbc;

    JdbcAssetNetworkRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<AssetNetwork> findEnabled(AssetNetworkKey key) {
        return jdbc.sql("""
                        SELECT an.token_contract, an.decimals, n.required_confirmations, n.address_format
                          FROM asset_networks an
                          JOIN networks n ON n.code = an.network_code
                         WHERE an.asset_code = :asset AND an.network_code = :network AND an.enabled
                        """)
                .param("asset", key.asset().value())
                .param("network", key.network().value())
                .query((row, index) -> new AssetNetwork(
                        key,
                        row.getString("token_contract"),
                        row.getInt("decimals"),
                        row.getInt("required_confirmations"),
                        AddressFormat.valueOf(row.getString("address_format"))))
                .optional();
    }
}
