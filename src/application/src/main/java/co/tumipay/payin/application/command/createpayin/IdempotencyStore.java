package co.tumipay.payin.application.command.createpayin;

import co.tumipay.payin.domain.merchant.model.MerchantId;
import java.util.Optional;

public interface IdempotencyStore {

    /**
     * Reserva la clave dentro de la transacción actual. Si otra transacción la está reservando, espera su resultado.
     *
     * @return false si la clave ya pertenece a otra petición confirmada
     */
    boolean tryReserve(IdempotencyRecord record);

    Optional<IdempotencyRecord> find(MerchantId merchantId, String key);
}
