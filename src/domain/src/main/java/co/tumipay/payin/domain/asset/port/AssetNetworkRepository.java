package co.tumipay.payin.domain.asset.port;

import co.tumipay.payin.domain.asset.model.AssetNetwork;
import co.tumipay.payin.domain.asset.model.AssetNetworkKey;
import co.tumipay.payin.domain.asset.model.NetworkCode;
import java.util.Optional;

public interface AssetNetworkRepository {

    Optional<AssetNetwork> findEnabled(AssetNetworkKey key);

    /**
     * Incluye combinaciones deshabilitadas, porque puede haber órdenes en curso.
     *
     * @param assetReference código del activo o contrato del token
     */
    Optional<AssetNetwork> findByReference(NetworkCode network, String assetReference);
}
