package co.tumipay.payin.infrastructure.adapter.out.custody;

import co.tumipay.payin.domain.custody.model.DepositAddress;
import co.tumipay.payin.domain.custody.model.DepositAddressRequest;

/** Un proveedor concreto. Agregar otro es implementar esta interfaz y asignarle redes en la configuración. */
public interface CustodyAdapter {

    String name();

    DepositAddress createDepositAddress(DepositAddressRequest request);
}
