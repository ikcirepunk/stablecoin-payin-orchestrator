package co.tumipay.payin.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import co.tumipay.payin.domain.asset.enums.AddressFormat;
import co.tumipay.payin.domain.asset.model.AssetAmount;
import co.tumipay.payin.domain.payin.model.CountryCode;
import co.tumipay.payin.domain.payin.model.Payer;
import co.tumipay.payin.domain.payin.model.WebhookUrl;
import co.tumipay.payin.domain.shared.exception.InvalidValueException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ValueObjectsTest {

    @ParameterizedTest
    @ValueSource(strings = {"", "0", "-1", "01", "1.5", "1e6", " 1", "+1", "١"})
    void rejectsAmountsThatAreNotPositiveIntegers(String amount) {
        assertThatThrownBy(() -> AssetAmount.parse("amount", amount)).isInstanceOf(InvalidValueException.class);
    }

    @Test
    void supportsUint256Amounts() {
        String max = "115792089237316195423570985008687907853269984665640564039457584007913129639935";
        assertThat(AssetAmount.parse("amount", max)).hasToString(max);
        assertThatThrownBy(() -> AssetAmount.parse("amount", "9".repeat(79))).isInstanceOf(InvalidValueException.class);
    }

    @Test
    void normalizesEvmAddresses() {
        assertThat(AddressFormat.EVM.parse("address", "0x" + "Ab".repeat(20)).value()).isEqualTo("0x" + "ab".repeat(20));
        assertThatThrownBy(() -> AddressFormat.STELLAR.parse("address", "0x" + "ab".repeat(20)))
                .isInstanceOf(InvalidValueException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "http://merchant.example", "merchant.example", "https://", "https://user:pw@merchant.example", "javascript:x"})
    void rejectsUnsafeWebhookUrls(String url) {
        assertThatThrownBy(() -> new WebhookUrl(url)).isInstanceOf(InvalidValueException.class);
    }

    @Test
    void validatesIsoCountries() {
        assertThatCode(() -> new CountryCode("CO")).doesNotThrowAnyException();
        assertThatThrownBy(() -> new CountryCode("ZZ")).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new CountryCode(null)).isInstanceOf(InvalidValueException.class);
    }

    @Test
    void neverPrintsPersonalData() {
        Payer payer = new Payer("CC", "1000000001", "Ada Prueba", "ada@example.com", null);
        assertThat(payer.toString()).doesNotContain("1000000001", "Ada", "example.com");
    }
}
