package co.tumipay.payin.domain.payin.port;

import co.tumipay.payin.domain.asset.model.BlockchainAddress;
import co.tumipay.payin.domain.asset.model.NetworkCode;
import co.tumipay.payin.domain.payin.model.PayinId;
import co.tumipay.payin.domain.payin.model.PayinOrder;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PayinOrderRepository {

    /** Rechaza un identificador de orden del comercio ya usado con DUPLICATE_MERCHANT_ORDER. */
    void add(PayinOrder order);

    /** Falla con CONCURRENT_MODIFICATION si la orden cambió desde que se leyó. */
    void update(PayinOrder order);

    Optional<PayinOrder> findById(PayinId id);

    Optional<PayinOrder> findByDepositAddress(NetworkCode network, BlockchainAddress address);

    /** Órdenes que aún esperan un pago y vencieron en {@code cutoff} o antes, de la más antigua a la más reciente. */
    List<PayinId> findOverdue(Instant cutoff, int limit);
}
