package co.tumipay.payin.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import co.tumipay.payin.application.shared.TransactionRunner;
import co.tumipay.payin.domain.asset.AddressFormat;
import co.tumipay.payin.domain.asset.AssetAmount;
import co.tumipay.payin.domain.asset.AssetCode;
import co.tumipay.payin.domain.asset.AssetNetworkKey;
import co.tumipay.payin.domain.asset.BlockchainAddress;
import co.tumipay.payin.domain.asset.NetworkCode;
import co.tumipay.payin.domain.custody.DepositAddress;
import co.tumipay.payin.domain.onchain.OnChainTransfer;
import co.tumipay.payin.domain.onchain.TransferKey;
import co.tumipay.payin.domain.onchain.TransferObservation;
import co.tumipay.payin.domain.payin.CountryCode;
import co.tumipay.payin.domain.payin.Payer;
import co.tumipay.payin.domain.payin.PayinDetails;
import co.tumipay.payin.domain.payin.PayinId;
import co.tumipay.payin.domain.payin.PayinOrder;
import co.tumipay.payin.domain.payin.PayinOrderRepository;
import co.tumipay.payin.domain.payin.PayinStatus;
import co.tumipay.payin.domain.payin.WebhookUrl;
import co.tumipay.payin.domain.shared.DomainException;
import co.tumipay.payin.domain.shared.ErrorCode;
import co.tumipay.payin.infrastructure.IntegrationTest;
import java.math.BigInteger;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class PayinOrderPersistenceTest extends IntegrationTest {

    private static final Instant T0 = Instant.parse("2026-01-10T10:00:00Z");
    private static final AssetNetworkKey USDC =
            new AssetNetworkKey(new AssetCode("USDC"), new NetworkCode("ETHEREUM"));
    private static final AssetAmount UINT256_MAX =
            new AssetAmount(BigInteger.TWO.pow(256).subtract(BigInteger.ONE));

    @Autowired
    private PayinOrderRepository orders;
    @Autowired
    private TransactionRunner transactions;

    private PayinId id;
    private BlockchainAddress deposit;
    private String txHash;

    @BeforeEach
    void setUp() {
        id = PayinId.random();
        deposit = AddressFormat.EVM.parse("address", "0x" + randomHex(40));
        txHash = "0x" + randomHex(64);
        PayinOrder order = PayinOrder.create(new PayinDetails(
                id, newMerchant().id(), "ORDER-1", USDC, UINT256_MAX, 12, new CountryCode("CO"),
                new WebhookUrl("https://merchant.example/hook"),
                new Payer("CC", "1000000001", "Ada Prueba", "ada@example.com", null),
                "Test", Map.of("cart", "77"), T0, T0.plusSeconds(3600)));
        order.assignDepositAddress(new DepositAddress(deposit, "simulated", "ref"), T0);
        transactions.inTransaction(() -> {
            orders.add(order);
            return null;
        });
    }

    private static String randomHex(int length) {
        return (UUID.randomUUID().toString() + UUID.randomUUID()).replace("-", "").substring(0, length);
    }

    private PayinOrder load() {
        return transactions.inTransaction(() -> orders.findById(id).orElseThrow());
    }

    private void save(PayinOrder order) {
        transactions.inTransaction(() -> {
            orders.update(order);
            return null;
        });
    }

    private TransferObservation observation(int confirmations, Instant at) {
        return new TransferObservation(
                new TransferKey(USDC.network(), txHash, 3), deposit, deposit, UINT256_MAX, 100, confirmations, at);
    }

    @Test
    void restoresTheWholeAggregate() {
        PayinOrder order = load();
        order.observeTransfer(observation(5, T0.plusSeconds(60)), T0);
        save(order);

        PayinOrder restored = load();
        assertThat(restored.details()).isEqualTo(order.details());
        assertThat(restored.status()).isEqualTo(PayinStatus.DETECTED);
        assertThat(restored.depositAddress()).isEqualTo(order.depositAddress());
        assertThat(restored.payment()).get().usingRecursiveComparison().isEqualTo(order.payment().orElseThrow());
    }

    @Test
    void linksTheHistoryToTheTransaction() {
        PayinOrder order = load();
        order.observeTransfer(observation(12, T0.plusSeconds(60)), T0);
        save(order);

        assertThat(jdbc.sql("""
                        SELECT h.to_status || ':' || coalesce(t.tx_hash, '-') FROM payin_status_history h
                          LEFT JOIN onchain_transactions t ON t.id = h.onchain_transaction_id
                         WHERE h.payin_id = :id ORDER BY h.id
                        """).param("id", id.value()).query(String.class).list())
                .containsExactly("CREATED:-", "AWAITING_PAYMENT:-", "DETECTED:" + txHash, "CONFIRMED:" + txHash);
    }

    @Test
    void rejectsAStaleAggregateEvenWhenOnlyATransferChanged() {
        PayinOrder detected = load();
        detected.observeTransfer(observation(1, T0.plusSeconds(60)), T0);
        save(detected);

        PayinOrder progressed = load();
        PayinOrder reorged = load();
        progressed.observeTransfer(observation(5, T0.plusSeconds(70)), T0);
        assertThat(progressed.status()).isEqualTo(PayinStatus.DETECTED);
        save(progressed);

        reorged.revertTransfer(observation(0, T0.plusSeconds(65)), T0);
        assertThatThrownBy(() -> save(reorged)).isInstanceOfSatisfying(
                DomainException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.CONCURRENT_MODIFICATION));
        assertThat(load().payment()).get().extracting(OnChainTransfer::confirmations).isEqualTo(5);
    }
}
