package co.tumipay.payin.domain.asset.model;

import co.tumipay.payin.domain.shared.Check;
import co.tumipay.payin.domain.shared.exception.InvalidValueException;
import java.math.BigInteger;
import java.util.regex.Pattern;

/** Monto positivo en unidades mínimas. El tope de 78 dígitos cubre un uint256. */
public record AssetAmount(BigInteger units) implements Comparable<AssetAmount> {

    private static final Pattern FORMAT = Pattern.compile("[1-9][0-9]{0,77}");
    private static final BigInteger LIMIT = BigInteger.TEN.pow(78);

    public AssetAmount {
        Check.required("amount", units);
        if (units.signum() <= 0 || units.compareTo(LIMIT) >= 0) {
            throw new InvalidValueException("amount", "must be positive and have at most 78 digits");
        }
    }

    public static AssetAmount parse(String field, String units) {
        return new AssetAmount(new BigInteger(Check.matches(field, units, FORMAT)));
    }

    @Override
    public int compareTo(AssetAmount other) {
        return units.compareTo(other.units);
    }

    @Override
    public String toString() {
        return units.toString();
    }
}
