package co.tumipay.payin.infrastructure.adapter.out.persistence.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "deposit_addresses")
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

    protected DepositAddressEntity() {
    }

    public DepositAddressEntity(
            PayinOrderEntity payin, String networkCode, String address, String provider, String providerReference) {
        this.payin = payin;
        this.networkCode = networkCode;
        this.address = address;
        this.provider = provider;
        this.providerReference = providerReference;
    }

    public String getAddress() {
        return address;
    }

    public String getProvider() {
        return provider;
    }

    public String getProviderReference() {
        return providerReference;
    }
}
