package co.tumipay.payin.infrastructure.adapter.out.persistence.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "asset_networks")
public class AssetNetworkEntity {

    @Id
    private Integer id;
    private String assetCode;
    private String networkCode;

    protected AssetNetworkEntity() {
    }

    public String getAssetCode() {
        return assetCode;
    }

    public String getNetworkCode() {
        return networkCode;
    }
}
