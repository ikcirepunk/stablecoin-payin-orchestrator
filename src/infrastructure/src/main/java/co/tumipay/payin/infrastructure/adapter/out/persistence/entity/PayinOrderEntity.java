package co.tumipay.payin.infrastructure.adapter.out.persistence.entity;

import co.tumipay.payin.domain.custody.model.DepositAddress;
import co.tumipay.payin.domain.onchain.model.OnChainTransfer;
import co.tumipay.payin.domain.onchain.model.TransferKey;
import co.tumipay.payin.domain.payin.enums.PayinStatus;
import co.tumipay.payin.domain.payin.enums.StatusReason;
import co.tumipay.payin.domain.payin.model.PayinDetails;
import co.tumipay.payin.domain.payin.model.PayinOrder;
import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigInteger;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "payin_orders")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PayinOrderEntity {

    @Id
    private UUID id;
    private UUID merchantId;
    private String merchantOrderId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payer_id")
    private PayerEntity payer;

    private String payerWalletAddress;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "asset_network_id")
    private AssetNetworkEntity assetNetwork;

    @Column(precision = 78, scale = 0)
    private BigInteger expectedAmount;

    private int requiredConfirmations;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 2)
    private String countryCode;

    private String webhookUrl;
    private String description;

    @Enumerated(EnumType.STRING)
    private PayinStatus status;

    @Enumerated(EnumType.STRING)
    private StatusReason statusReason;

    private Instant createdAt;
    private Instant expiresAt;

    @Version
    private Long version;

    @ElementCollection
    @CollectionTable(name = "payin_order_metadata", joinColumns = @JoinColumn(name = "payin_id"))
    @MapKeyColumn(name = "key")
    @Column(name = "value")
    private Map<String, String> metadata = new HashMap<>();

    @OneToOne(mappedBy = "payin", cascade = CascadeType.PERSIST)
    private DepositAddressEntity depositAddress;

    @OneToMany(mappedBy = "payin", cascade = CascadeType.PERSIST)
    private List<OnchainTransactionEntity> transactions = new ArrayList<>();

    public PayinOrderEntity(PayinOrder order, PayerEntity payer, AssetNetworkEntity assetNetwork) {
        PayinDetails details = order.details();
        this.id = details.id().value();
        this.merchantId = details.merchantId().value();
        this.merchantOrderId = details.merchantOrderId();
        this.payer = payer;
        this.payerWalletAddress =
                details.payer().walletAddress() == null ? null : details.payer().walletAddress().value();
        this.assetNetwork = assetNetwork;
        this.expectedAmount = details.expectedAmount().units();
        this.requiredConfirmations = details.requiredConfirmations();
        this.countryCode = details.country().value();
        this.webhookUrl = details.webhookUrl().value();
        this.description = details.description();
        this.createdAt = details.createdAt();
        this.expiresAt = details.expiresAt();
        this.metadata.putAll(details.metadata());
        update(order);
    }

    public final void update(PayinOrder order) {
        status = order.status();
        statusReason = order.statusReason().orElse(null);
        if (depositAddress == null) {
            depositAddress = order.depositAddress().map(this::toEntity).orElse(null);
        }
        for (OnChainTransfer transfer : order.transfers()) {
            findTransaction(transfer.key()).ifPresentOrElse(
                    known -> known.update(transfer),
                    () -> transactions.add(new OnchainTransactionEntity(this, transfer)));
        }
    }

    public Optional<OnchainTransactionEntity> findTransaction(TransferKey key) {
        return transactions.stream().filter(transaction -> transaction.represents(key)).findFirst();
    }

    private DepositAddressEntity toEntity(DepositAddress address) {
        return new DepositAddressEntity(
                this, assetNetwork.getNetworkCode(), address.address().value(), address.provider(),
                address.providerReference());
    }
}
