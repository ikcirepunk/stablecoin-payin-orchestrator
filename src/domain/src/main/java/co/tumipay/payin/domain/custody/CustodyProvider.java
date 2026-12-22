package co.tumipay.payin.domain.custody;

public interface CustodyProvider {

    /**
     * Idempotente por orden: repetir la solicitud devuelve la misma dirección.
     *
     * @throws CustodyUnavailableException falla temporal; se puede reintentar
     * @throws CustodyRejectedException    rechazo definitivo
     */
    DepositAddress createDepositAddress(DepositAddressRequest request);
}
