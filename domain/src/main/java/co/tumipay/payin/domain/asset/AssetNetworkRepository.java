package co.tumipay.payin.domain.asset;

import java.util.Optional;

public interface AssetNetworkRepository {

    Optional<AssetNetwork> findEnabled(AssetNetworkKey key);
}
