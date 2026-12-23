package co.tumipay.payin.domain.payin.model;

import co.tumipay.payin.domain.asset.model.BlockchainAddress;
import co.tumipay.payin.domain.shared.Check;
import java.util.regex.Pattern;

/** {@code walletAddress} es opcional: el origen declarado para controles de Travel Rule y KYT. */
public record Payer(
        String documentType, String documentNumber, String fullName, String email, BlockchainAddress walletAddress) {

    private static final Pattern DOCUMENT_TYPE = Pattern.compile("[A-Z]{2,10}");
    private static final Pattern DOCUMENT_NUMBER = Pattern.compile("[A-Za-z0-9-]{3,30}");
    private static final Pattern EMAIL = Pattern.compile("[^\\s@]{1,64}@[^\\s@.]+(\\.[^\\s@.]+)+");

    public Payer {
        Check.matches("payer.document_type", documentType, DOCUMENT_TYPE);
        Check.matches("payer.document_number", documentNumber, DOCUMENT_NUMBER);
        Check.text("payer.full_name", fullName, 150);
        Check.maxLength("payer.email", email, 254);
        Check.matches("payer.email", email, EMAIL);
    }

    /** Evita que los datos personales terminen en un log. */
    @Override
    public String toString() {
        return "Payer[redacted]";
    }
}
