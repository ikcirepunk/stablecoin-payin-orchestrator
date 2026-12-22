package co.tumipay.payin.infrastructure.security;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * HMAC-SHA256 sobre {@code <timestamp>.<cuerpo>}. Firmar la fecha impide reenviar un mensaje antiguo
 * con una fecha nueva.
 */
public final class HmacSignature {

    private static final String ALGORITHM = "HmacSHA256";
    private static final String PREFIX = "sha256=";

    private HmacSignature() {
    }

    public static String sign(String secret, String timestamp, byte[] body) {
        byte[] key = secret.getBytes(StandardCharsets.UTF_8);
        return PREFIX + HexFormat.of().formatHex(digest(key, (timestamp + ".").getBytes(StandardCharsets.UTF_8), body));
    }

    /** Compara en tiempo constante, para no revelar cuántos caracteres coinciden. */
    public static boolean matches(String received, String secret, String timestamp, byte[] body) {
        byte[] expected = sign(secret, timestamp, body).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, received.getBytes(StandardCharsets.UTF_8));
    }

    static byte[] digest(byte[] key, byte[]... parts) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(key, ALGORITHM));
            for (byte[] part : parts) {
                mac.update(part);
            }
            return mac.doFinal();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(ALGORITHM + " is required by the Java platform", e);
        }
    }
}
