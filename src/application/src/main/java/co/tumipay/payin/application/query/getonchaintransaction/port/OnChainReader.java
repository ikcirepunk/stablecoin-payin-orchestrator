package co.tumipay.payin.application.query.getonchaintransaction.port;

import co.tumipay.payin.application.query.getonchaintransaction.OnChainTransactionView;
import co.tumipay.payin.domain.asset.model.NetworkCode;
import java.util.Optional;

/** Lectura directa de la red. No firma ni envía transacciones. */
public interface OnChainReader {

    boolean canRead(NetworkCode network);

    /** @return vacío si la transacción no existe o todavía no está en un bloque */
    Optional<OnChainTransactionView> find(NetworkCode network, String txHash);
}
