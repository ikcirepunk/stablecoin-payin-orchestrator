package co.tumipay.payin.infrastructure.adapter.out.persistence.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "asset_networks")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AssetNetworkEntity {

    @Id
    private Integer id;
    private String assetCode;
    private String networkCode;
}
