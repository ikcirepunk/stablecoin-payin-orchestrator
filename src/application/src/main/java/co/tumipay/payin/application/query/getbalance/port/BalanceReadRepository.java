package co.tumipay.payin.application.query.getbalance.port;

import co.tumipay.payin.domain.asset.model.AssetCode;
import co.tumipay.payin.domain.merchant.model.MerchantId;
import java.math.BigInteger;
import java.util.List;

public interface BalanceReadRepository {

    /** Un saldo por cada red del activo, también si es cero. Vacío si el activo no existe. */
    List<NetworkBalance> find(MerchantId merchantId, AssetCode asset);

    record NetworkBalance(String network, int decimals, BigInteger units) {
    }
}
