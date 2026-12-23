package co.tumipay.payin.application.command.createpayin.service;

import co.tumipay.payin.application.command.createpayin.CreatePayinCommand;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;

/** Huella del contenido de la petición. Permite detectar una clave reutilizada sin guardar el cuerpo. */
public final class RequestFingerprint {

    private RequestFingerprint() {
    }

    public static String of(CreatePayinCommand command) {
        StringBuilder canonical = new StringBuilder();
        append(canonical, command.merchantOrderId());
        append(canonical, command.expectedAmount());
        append(canonical, command.asset());
        append(canonical, command.network());
        append(canonical, command.country());
        append(canonical, command.webhookUrl());
        append(canonical, command.payer().documentType());
        append(canonical, command.payer().documentNumber());
        append(canonical, command.payer().fullName());
        append(canonical, command.payer().email());
        append(canonical, command.payer().walletAddress());
        append(canonical, command.description());
        append(canonical, command.expiresInMinutes());
        Map<String, String> metadata = command.metadata() == null ? Map.of() : command.metadata();
        new TreeMap<>(metadata).forEach((key, value) -> {
            append(canonical, key);
            append(canonical, value);
        });
        return sha256(canonical.toString());
    }

    /** El prefijo de longitud evita que dos peticiones distintas produzcan la misma cadena. */
    private static void append(StringBuilder target, Object value) {
        if (value == null) {
            target.append("-;");
            return;
        }
        String text = value.toString();
        target.append(text.length()).append(':').append(text).append(';');
    }

    private static String sha256(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required by the Java platform", e);
        }
    }
}
