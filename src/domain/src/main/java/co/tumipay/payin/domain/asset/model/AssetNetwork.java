package co.tumipay.payin.domain.asset.model;

import co.tumipay.payin.domain.asset.enums.AddressFormat;
import co.tumipay.payin.domain.shared.Check;
import co.tumipay.payin.domain.shared.exception.InvalidValueException;

public record AssetNetwork(
        AssetNetworkKey key,
        String tokenContract,
        int decimals,
        int requiredConfirmations,
        AddressFormat addressFormat) {

    public AssetNetwork {
        Check.required("key", key);
        Check.required("address_format", addressFormat);
        Check.text("token_contract", tokenContract, 128);
        if (decimals < 0) {
            throw new InvalidValueException("decimals", "must not be negative");
        }
        if (requiredConfirmations < 1) {
            throw new InvalidValueException("required_confirmations", "must be at least 1");
        }
    }
}
