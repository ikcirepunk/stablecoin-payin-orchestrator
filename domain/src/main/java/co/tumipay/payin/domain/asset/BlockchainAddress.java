package co.tumipay.payin.domain.asset;

import co.tumipay.payin.domain.shared.Check;

/** Dirección ya normalizada. Para una entrada externa se crea con {@link AddressFormat#parse}. */
public record BlockchainAddress(String value) {

    public BlockchainAddress {
        Check.text("address", value, 128);
    }
}
