package co.tumipay.payin.domain;

import static co.tumipay.payin.domain.payin.model.PayinOrderFixture.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import co.tumipay.payin.domain.asset.enums.AddressFormat;
import co.tumipay.payin.domain.asset.model.AssetAmount;
import co.tumipay.payin.domain.asset.model.AssetNetwork;
import co.tumipay.payin.domain.custody.enums.CustodyEventType;
import co.tumipay.payin.domain.custody.model.CustodyEvent;
import co.tumipay.payin.domain.ledger.enums.AccountType;
import co.tumipay.payin.domain.ledger.model.LedgerAccount;
import co.tumipay.payin.domain.onchain.model.TransferKey;
import co.tumipay.payin.domain.payin.model.PayinDetails;
import co.tumipay.payin.domain.shared.exception.InvalidValueException;
import java.math.BigInteger;
import java.time.Instant;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

/** Ningún objeto del dominio puede existir con datos inválidos, sin importar quién lo construya. */
class InvariantsTest {

    private static void assertInvalid(String field, ThrowingCallable construction) {
        assertThatThrownBy(construction).isInstanceOfSatisfying(
                InvalidValueException.class, e -> assertThat(e.field()).isEqualTo(field));
    }

    private static PayinDetails details(int required, Instant expiresAt, Map<String, String> metadata) {
        PayinDetails valid = created().details();
        return new PayinDetails(
                valid.id(), valid.merchantId(), valid.merchantOrderId(), valid.assetNetwork(), valid.expectedAmount(),
                required, valid.country(), valid.webhookUrl(), valid.payer(), null, metadata, T0, expiresAt);
    }

    private static CustodyEvent event(String id, long block, int confirmations) {
        return new CustodyEvent(
                "simulated", id, CustodyEventType.TRANSFER_DETECTED,
                new TransferKey(USDC_ETHEREUM.network(), "0x" + "a".repeat(64), 0), "from", "to", "USDC",
                amount(1), block, confirmations, T0);
    }

    @Test
    void ordersRequireAValidAgreement() {
        assertInvalid("required_confirmations", () -> details(0, EXPIRES_AT, null));
        assertInvalid("expires_at", () -> details(1, T0, null));
        assertThat(details(1, EXPIRES_AT, null).metadata()).isEmpty();
    }

    @Test
    void metadataIsBounded() {
        Map<String, String> tooMany = IntStream.rangeClosed(1, 21).boxed()
                .collect(Collectors.toMap(i -> "key" + i, i -> "value"));
        assertInvalid("metadata", () -> details(1, EXPIRES_AT, tooMany));
        assertInvalid("metadata", () -> details(1, EXPIRES_AT, Map.of("k".repeat(41), "value")));
        assertInvalid("metadata", () -> details(1, EXPIRES_AT, Map.of("key", "v".repeat(256))));
        assertInvalid("metadata", () -> details(1, EXPIRES_AT, Map.of(" ", "value")));
        assertThat(details(1, EXPIRES_AT, Map.of("key", "value")).metadata()).containsEntry("key", "value");
    }

    @Test
    void amountsArePositive() {
        assertInvalid("amount", () -> new AssetAmount(BigInteger.ZERO));
        assertInvalid("amount", () -> new AssetAmount(null));
        assertInvalid("amount", () -> new AssetAmount(BigInteger.TEN.pow(78)));
    }

    @Test
    void onlyMerchantBalancesHaveAnOwner() {
        assertInvalid("merchant_id", () -> new LedgerAccount(AccountType.MERCHANT_BALANCE, null, USDC_ETHEREUM));
        assertInvalid("merchant_id", () -> new LedgerAccount(
                AccountType.CUSTODY, created().details().merchantId(), USDC_ETHEREUM));
    }

    @Test
    void chainPositionsAreNotNegative() {
        assertInvalid("log_index", () -> new TransferKey(USDC_ETHEREUM.network(), "0x" + "a".repeat(64), -1));
        assertInvalid("block_number", () -> transfer(1).block(-1).build());
        assertInvalid("confirmations", () -> transfer(1).confirmations(-1).build());
        assertInvalid("block_number", () -> event("evt-1", -1, 0));
        assertInvalid("confirmations", () -> event("evt-1", 0, -1));
        assertInvalid("event_id", () -> event(" ", 0, 0));
        assertThat(event("evt-1", 0, 0).network()).isEqualTo(USDC_ETHEREUM.network());
    }

    @Test
    void assetNetworksHaveAUsableConfiguration() {
        assertInvalid("decimals", () -> new AssetNetwork(USDC_ETHEREUM, "0xabc", -1, 1, AddressFormat.EVM));
        assertInvalid("required_confirmations", () -> new AssetNetwork(USDC_ETHEREUM, "0xabc", 6, 0, AddressFormat.EVM));
    }
}
