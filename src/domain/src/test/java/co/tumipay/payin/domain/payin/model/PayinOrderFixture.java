package co.tumipay.payin.domain.payin.model;

import co.tumipay.payin.domain.asset.enums.AddressFormat;
import co.tumipay.payin.domain.asset.model.AssetAmount;
import co.tumipay.payin.domain.asset.model.AssetCode;
import co.tumipay.payin.domain.asset.model.AssetNetworkKey;
import co.tumipay.payin.domain.asset.model.BlockchainAddress;
import co.tumipay.payin.domain.asset.model.NetworkCode;
import co.tumipay.payin.domain.custody.model.DepositAddress;
import co.tumipay.payin.domain.merchant.model.MerchantId;
import co.tumipay.payin.domain.onchain.model.TransferKey;
import co.tumipay.payin.domain.onchain.model.TransferObservation;
import java.math.BigInteger;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public final class PayinOrderFixture {

    public static final Instant T0 = Instant.parse("2026-01-10T10:00:00Z");
    public static final Instant EXPIRES_AT = T0.plus(Duration.ofHours(1));
    public static final int REQUIRED = 12;
    public static final long EXPECTED = 1_000_000;
    public static final AssetNetworkKey USDC_ETHEREUM =
            new AssetNetworkKey(new AssetCode("USDC"), new NetworkCode("ETHEREUM"));
    private static final BlockchainAddress DEPOSIT = address("a");

    private PayinOrderFixture() {
    }

    public static PayinOrder created() {
        return PayinOrder.create(new PayinDetails(
                PayinId.random(), new MerchantId(UUID.randomUUID()), "ORDER-1", USDC_ETHEREUM,
                amount(EXPECTED), REQUIRED, new CountryCode("CO"), new WebhookUrl("https://merchant.example/hook"),
                new Payer("CC", "1000000001", "Ada Prueba", "ada@example.com", null),
                null, Map.of(), T0, EXPIRES_AT));
    }

    public static PayinOrder awaitingPayment() {
        PayinOrder order = created();
        order.assignDepositAddress(new DepositAddress(DEPOSIT, "simulated", "ref-1"), T0);
        return order;
    }

    public static PayinOrder detected() {
        PayinOrder order = awaitingPayment();
        order.observeTransfer(transfer(1).build(), T0);
        return order;
    }

    public static PayinOrder confirmed() {
        PayinOrder order = awaitingPayment();
        order.observeTransfer(transfer(1).confirmations(REQUIRED).build(), T0);
        return order;
    }

    public static PayinOrder settled() {
        PayinOrder order = confirmed();
        order.settle(T0);
        return order;
    }

    public static AssetAmount amount(long units) {
        return new AssetAmount(BigInteger.valueOf(units));
    }

    /** Transferencia válida; {@code n} distingue una transacción de otra. */
    public static Transfer transfer(int n) {
        return new Transfer(n, EXPECTED, 100, 1, T0.plusSeconds(60));
    }

    private static BlockchainAddress address(String digit) {
        return AddressFormat.EVM.parse("address", "0x" + digit.repeat(40));
    }

    public record Transfer(int n, long units, long block, int confirmations, Instant at) {

        public Transfer units(long value) {
            return new Transfer(n, value, block, confirmations, at);
        }

        public Transfer block(long value) {
            return new Transfer(n, units, value, confirmations, at);
        }

        public Transfer confirmations(int value) {
            return new Transfer(n, units, block, value, at);
        }

        public Transfer at(Instant value) {
            return new Transfer(n, units, block, confirmations, value);
        }

        public TransferObservation build() {
            return new TransferObservation(
                    new TransferKey(USDC_ETHEREUM.network(), "0x%064x".formatted(n), 0),
                    address("b"), DEPOSIT, amount(units), block, confirmations, at);
        }
    }
}
