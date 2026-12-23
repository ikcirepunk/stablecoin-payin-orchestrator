package co.tumipay.payin.domain.onchain.model;

import co.tumipay.payin.domain.asset.model.NetworkCode;
import co.tumipay.payin.domain.shared.Check;
import co.tumipay.payin.domain.shared.exception.InvalidValueException;
import java.util.Locale;
import java.util.regex.Pattern;

/** Identidad de una transferencia. Una transacción puede contener varias, por eso no basta el hash. */
public record TransferKey(NetworkCode network, String txHash, int logIndex) {

    private static final Pattern HASH = Pattern.compile("(0x)?[0-9a-fA-F]{64}");

    public TransferKey {
        Check.required("network", network);
        txHash = Check.matches("tx_hash", txHash, HASH).toLowerCase(Locale.ROOT);
        if (logIndex < 0) {
            throw new InvalidValueException("log_index", "must not be negative");
        }
    }
}
