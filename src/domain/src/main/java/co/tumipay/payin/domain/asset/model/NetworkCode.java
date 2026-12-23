package co.tumipay.payin.domain.asset.model;

import co.tumipay.payin.domain.shared.Check;
import java.util.regex.Pattern;

public record NetworkCode(String value) {

    private static final Pattern FORMAT = Pattern.compile("[A-Z0-9_]{2,20}");

    public NetworkCode {
        Check.matches("network", value, FORMAT);
    }
}
