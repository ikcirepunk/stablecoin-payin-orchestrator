package co.tumipay.payin.infrastructure.security;

import co.tumipay.payin.domain.merchant.model.MerchantId;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

/**
 * Cada comercio verifica con su propio secreto, así que no puede firmar avisos para otro. Se deriva del secreto
 * maestro para no guardar secretos en la base.
 */
public final class MerchantSigningSecret {

    private MerchantSigningSecret() {
    }

    public static String derive(String masterSecret, MerchantId merchantId) {
        byte[] key = masterSecret.getBytes(StandardCharsets.UTF_8);
        byte[] merchant = merchantId.value().toString().getBytes(StandardCharsets.UTF_8);
        return HexFormat.of().formatHex(HmacSignature.digest(key, merchant));
    }
}
