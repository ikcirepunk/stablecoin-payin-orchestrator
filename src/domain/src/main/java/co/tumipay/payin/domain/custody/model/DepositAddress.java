package co.tumipay.payin.domain.custody.model;

import co.tumipay.payin.domain.asset.model.BlockchainAddress;
import co.tumipay.payin.domain.shared.Check;

public record DepositAddress(BlockchainAddress address, String provider, String providerReference) {

    public DepositAddress {
        Check.required("address", address);
        Check.text("provider", provider, 40);
        Check.text("provider_reference", providerReference, 128);
    }
}
