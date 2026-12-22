package co.tumipay.payin.domain.payin;

import co.tumipay.payin.domain.asset.BlockchainAddress;
import co.tumipay.payin.domain.asset.NetworkCode;
import java.util.Optional;

public interface PayinOrderRepository {

    /** Rechaza un identificador de orden del comercio ya usado con DUPLICATE_MERCHANT_ORDER. */
    void add(PayinOrder order);

    /** Falla con CONCURRENT_MODIFICATION si la orden cambió desde que se leyó. */
    void update(PayinOrder order);

    Optional<PayinOrder> findById(PayinId id);

    Optional<PayinOrder> findByDepositAddress(NetworkCode network, BlockchainAddress address);
}
