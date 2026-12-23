package co.tumipay.payin.infrastructure.adapter.out.persistence.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "deposit_addresses")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DepositAddressEntity {

    @Id
    private UUID payinId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payin_id")
    private PayinOrderEntity payin;

    private String networkCode;
    private String address;
    private String provider;
    private String providerReference;

    public DepositAddressEntity(
            PayinOrderEntity payin, String networkCode, String address, String provider, String providerReference) {
        this.payin = payin;
        this.networkCode = networkCode;
        this.address = address;
        this.provider = provider;
        this.providerReference = providerReference;
    }
}
