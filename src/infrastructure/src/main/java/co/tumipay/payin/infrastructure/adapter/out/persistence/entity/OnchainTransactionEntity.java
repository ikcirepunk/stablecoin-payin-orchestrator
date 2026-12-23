package co.tumipay.payin.infrastructure.adapter.out.persistence.entity;

import co.tumipay.payin.domain.onchain.enums.TransferStatus;
import co.tumipay.payin.domain.onchain.model.OnChainTransfer;
import co.tumipay.payin.domain.onchain.model.TransferKey;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigInteger;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "onchain_transactions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OnchainTransactionEntity {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payin_id")
    private PayinOrderEntity payin;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "asset_network_id")
    private AssetNetworkEntity assetNetwork;

    private String txHash;
    private int logIndex;
    private String fromAddress;
    private String toAddress;

    @Column(precision = 78, scale = 0)
    private BigInteger amount;

    private long blockNumber;
    private int confirmations;

    @Enumerated(EnumType.STRING)
    private TransferStatus status;

    private boolean allocated;
    private Instant lastEventAt;

    public OnchainTransactionEntity(PayinOrderEntity payin, OnChainTransfer transfer) {
        this.id = UUID.randomUUID();
        this.payin = payin;
        this.assetNetwork = payin.getAssetNetwork();
        this.txHash = transfer.key().txHash();
        this.logIndex = transfer.key().logIndex();
        this.fromAddress = transfer.from().value();
        this.toAddress = transfer.to().value();
        this.amount = transfer.amount().units();
        update(transfer);
    }

    public final void update(OnChainTransfer transfer) {
        this.blockNumber = transfer.blockNumber();
        this.confirmations = transfer.confirmations();
        this.status = transfer.status();
        this.allocated = transfer.isAllocated();
        this.lastEventAt = transfer.lastEventAt();
    }

    public boolean represents(TransferKey key) {
        return txHash.equals(key.txHash()) && logIndex == key.logIndex();
    }
}
