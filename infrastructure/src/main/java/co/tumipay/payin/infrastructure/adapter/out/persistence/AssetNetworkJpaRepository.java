package co.tumipay.payin.infrastructure.adapter.out.persistence;

import co.tumipay.payin.infrastructure.adapter.out.persistence.entity.AssetNetworkEntity;
import java.util.Optional;
import org.springframework.data.repository.Repository;

interface AssetNetworkJpaRepository extends Repository<AssetNetworkEntity, Integer> {

    Optional<AssetNetworkEntity> findByAssetCodeAndNetworkCode(String assetCode, String networkCode);
}
