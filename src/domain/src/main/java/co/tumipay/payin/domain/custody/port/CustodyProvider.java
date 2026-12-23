package co.tumipay.payin.domain.custody.port;

import co.tumipay.payin.domain.custody.exception.CustodyRejectedException;
import co.tumipay.payin.domain.custody.exception.CustodyUnavailableException;
import co.tumipay.payin.domain.custody.model.DepositAddress;
import co.tumipay.payin.domain.custody.model.DepositAddressRequest;

public interface CustodyProvider {

    /**
     * Idempotente por orden: repetir la solicitud devuelve la misma dirección.
     *
     * @throws CustodyUnavailableException falla temporal; se puede reintentar
     * @throws CustodyRejectedException    rechazo definitivo
     */
    DepositAddress createDepositAddress(DepositAddressRequest request);
}
