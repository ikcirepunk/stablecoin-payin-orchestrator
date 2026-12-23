package co.tumipay.payin.domain.asset.enums;

import co.tumipay.payin.domain.asset.model.BlockchainAddress;
import co.tumipay.payin.domain.shared.Check;
import java.util.Locale;
import java.util.regex.Pattern;

/** Familia de direcciones. Varias redes comparten formato, así que agregar una red EVM no cambia este enum. */
public enum AddressFormat {

    EVM("0x[0-9a-fA-F]{40}") {
        @Override
        String normalize(String address) {
            return address.toLowerCase(Locale.ROOT);
        }
    },
    STELLAR("G[A-Z2-7]{55}") {
        @Override
        String normalize(String address) {
            return address;
        }
    };

    private final Pattern pattern;

    AddressFormat(String regex) {
        this.pattern = Pattern.compile(regex);
    }

    abstract String normalize(String address);

    public BlockchainAddress parse(String field, String address) {
        return new BlockchainAddress(normalize(Check.matches(field, address, pattern)));
    }
}
