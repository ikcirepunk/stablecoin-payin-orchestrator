package co.tumipay.payin.application.query.getonchaintransaction;

import co.tumipay.payin.application.shared.Query;
import co.tumipay.payin.domain.asset.model.NetworkCode;
import co.tumipay.payin.domain.shared.Check;
import java.util.Locale;
import java.util.regex.Pattern;

public record GetOnChainTransactionQuery(NetworkCode network, String txHash)
        implements Query<OnChainTransactionView> {

    private static final Pattern EVM_HASH = Pattern.compile("0x[0-9a-fA-F]{64}");

    public GetOnChainTransactionQuery {
        Check.required("network", network);
        txHash = Check.matches("tx_hash", txHash, EVM_HASH).toLowerCase(Locale.ROOT);
    }
}
