package co.tumipay.payin.infrastructure.adapter.out.persistence;

import co.tumipay.payin.domain.asset.AssetAmount;
import co.tumipay.payin.domain.asset.AssetCode;
import co.tumipay.payin.domain.asset.AssetNetworkKey;
import co.tumipay.payin.domain.asset.BlockchainAddress;
import co.tumipay.payin.domain.asset.NetworkCode;
import co.tumipay.payin.domain.custody.DepositAddress;
import co.tumipay.payin.domain.merchant.MerchantId;
import co.tumipay.payin.domain.onchain.OnChainTransfer;
import co.tumipay.payin.domain.onchain.TransferKey;
import co.tumipay.payin.domain.onchain.TransferObservation;
import co.tumipay.payin.domain.payin.CountryCode;
import co.tumipay.payin.domain.payin.Payer;
import co.tumipay.payin.domain.payin.PayinDetails;
import co.tumipay.payin.domain.payin.PayinId;
import co.tumipay.payin.domain.payin.PayinOrder;
import co.tumipay.payin.domain.payin.WebhookUrl;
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
