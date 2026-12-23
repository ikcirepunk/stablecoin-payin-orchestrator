package co.tumipay.payin.domain.ledger.model;

import co.tumipay.payin.domain.asset.model.AssetNetworkKey;
import co.tumipay.payin.domain.ledger.enums.AccountType;
import co.tumipay.payin.domain.merchant.model.MerchantId;
import co.tumipay.payin.domain.shared.Check;
import co.tumipay.payin.domain.shared.exception.InvalidValueException;

/** {@code merchantId} es nulo en las cuentas de custodia. */
public record LedgerAccount(AccountType type, MerchantId merchantId, AssetNetworkKey assetNetwork) {

    public LedgerAccount {
        Check.required("account_type", type);
        Check.required("asset_network", assetNetwork);
        if ((type == AccountType.MERCHANT_BALANCE) != (merchantId != null)) {
            throw new InvalidValueException("merchant_id", "is required only for merchant balance accounts");
        }
    }

    public static LedgerAccount custody(AssetNetworkKey assetNetwork) {
        return new LedgerAccount(AccountType.CUSTODY, null, assetNetwork);
    }

    public static LedgerAccount merchantBalance(MerchantId merchantId, AssetNetworkKey assetNetwork) {
        return new LedgerAccount(AccountType.MERCHANT_BALANCE, merchantId, assetNetwork);
    }
}
