package co.tumipay.payin.domain.asset.model;

import co.tumipay.payin.domain.shared.Check;
import java.util.regex.Pattern;

public record AssetCode(String value) {

    private static final Pattern FORMAT = Pattern.compile("[A-Z0-9]{2,12}");

    public AssetCode {
        Check.matches("asset", value, FORMAT);
    }
}
