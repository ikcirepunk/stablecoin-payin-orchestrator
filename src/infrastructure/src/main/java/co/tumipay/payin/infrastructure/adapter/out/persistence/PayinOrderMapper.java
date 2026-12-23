package co.tumipay.payin.infrastructure.adapter.out.persistence;

import co.tumipay.payin.domain.asset.model.AssetAmount;
import co.tumipay.payin.domain.asset.model.AssetCode;
import co.tumipay.payin.domain.asset.model.AssetNetworkKey;
import co.tumipay.payin.domain.asset.model.BlockchainAddress;
import co.tumipay.payin.domain.asset.model.NetworkCode;
import co.tumipay.payin.domain.custody.model.DepositAddress;
import co.tumipay.payin.domain.merchant.model.MerchantId;
import co.tumipay.payin.domain.onchain.model.OnChainTransfer;
import co.tumipay.payin.domain.onchain.model.TransferKey;
import co.tumipay.payin.domain.onchain.model.TransferObservation;
import co.tumipay.payin.domain.payin.model.CountryCode;
import co.tumipay.payin.domain.payin.model.Payer;
import co.tumipay.payin.domain.payin.model.PayinDetails;
import co.tumipay.payin.domain.payin.model.PayinId;
import co.tumipay.payin.domain.payin.model.PayinOrder;
import co.tumipay.payin.domain.payin.model.WebhookUrl;
import co.tumipay.payin.infrastructure.adapter.out.persistence.entity.DepositAddressEntity;
import co.tumipay.payin.infrastructure.adapter.out.persistence.entity.OnchainTransactionEntity;
import co.tumipay.payin.infrastructure.adapter.out.persistence.entity.PayerEntity;
import co.tumipay.payin.infrastructure.adapter.out.persistence.entity.PayinOrderEntity;

final class PayinOrderMapper {

    private PayinOrderMapper() {
    }

    static PayinOrder toDomain(PayinOrderEntity entity) {
        AssetNetworkKey assetNetwork = new AssetNetworkKey(
                new AssetCode(entity.getAssetNetwork().getAssetCode()),
                new NetworkCode(entity.getAssetNetwork().getNetworkCode()));
        PayinDetails details = new PayinDetails(
                new PayinId(entity.getId()),
                new MerchantId(entity.getMerchantId()),
                entity.getMerchantOrderId(),
                assetNetwork,
                new AssetAmount(entity.getExpectedAmount()),
                entity.getRequiredConfirmations(),
                new CountryCode(entity.getCountryCode()),
                new WebhookUrl(entity.getWebhookUrl()),
                toDomain(entity.getPayer(), entity.getPayerWalletAddress()),
                entity.getDescription(),
                entity.getMetadata(),
                entity.getCreatedAt(),
                entity.getExpiresAt());
        return PayinOrder.restore(
                details, entity.getStatus(), entity.getStatusReason(), toDomain(entity.getDepositAddress()),
                entity.getTransactions().stream().map(t -> toDomain(t, assetNetwork.network())).toList(),
                entity.getVersion());
    }

    private static Payer toDomain(PayerEntity payer, String wallet) {
        return new Payer(
                payer.getDocumentType(), payer.getDocumentNumber(), payer.getFullName(), payer.getEmail(),
                wallet == null ? null : new BlockchainAddress(wallet));
    }

    private static DepositAddress toDomain(DepositAddressEntity entity) {
        return entity == null
                ? null
                : new DepositAddress(
                        new BlockchainAddress(entity.getAddress()), entity.getProvider(), entity.getProviderReference());
    }

    private static OnChainTransfer toDomain(OnchainTransactionEntity entity, NetworkCode network) {
        TransferObservation last = new TransferObservation(
                new TransferKey(network, entity.getTxHash(), entity.getLogIndex()),
                new BlockchainAddress(entity.getFromAddress()),
                new BlockchainAddress(entity.getToAddress()),
                new AssetAmount(entity.getAmount()),
                entity.getBlockNumber(),
                entity.getConfirmations(),
                entity.getLastEventAt());
        return OnChainTransfer.restore(last, entity.getStatus(), entity.isAllocated());
    }
}
