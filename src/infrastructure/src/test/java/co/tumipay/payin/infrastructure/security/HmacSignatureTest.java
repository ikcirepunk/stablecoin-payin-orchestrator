package co.tumipay.payin.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import co.tumipay.payin.domain.merchant.model.MerchantId;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class HmacSignatureTest {

    private static final byte[] BODY = "{\"a\":1}".getBytes(StandardCharsets.UTF_8);

    /** Valor calculado con openssl: así se comprueba lo que verán los integradores, no solo nuestro propio código. */
    @Test
    void matchesAnIndependentImplementation() {
        assertThat(HmacSignature.sign("secret", "1700000000", BODY)).isEqualTo("sha256=49f24e537407743fa4a0242bb63b94b9a47ee99cbbe071ccd8a22550ae411686");
    }

    @Test
    void eachMerchantHasItsOwnSecret() {
        MerchantId merchant = new MerchantId(UUID.fromString("00000000-0000-0000-0000-000000000001"));
        assertThat(MerchantSigningSecret.derive("master", merchant)).isEqualTo("986fcef13f2a2be8451c37a60f53d9e875065b3413914bf301a6de4b8ec0147d")
                .isNotEqualTo(MerchantSigningSecret.derive("master", new MerchantId(UUID.randomUUID())));
    }
}
