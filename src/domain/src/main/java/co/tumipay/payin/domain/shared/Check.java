package co.tumipay.payin.domain.shared;

import co.tumipay.payin.domain.shared.exception.InvalidValueException;
import java.util.regex.Pattern;

public final class Check {

    private Check() {
    }

    public static <T> T required(String field, T value) {
        if (value == null) {
            throw new InvalidValueException(field, "is required");
        }
        return value;
    }

    public static String matches(String field, String value, Pattern pattern) {
        if (!pattern.matcher(required(field, value)).matches()) {
            throw new InvalidValueException(field, "has an invalid format");
        }
        return value;
    }

    public static String text(String field, String value, int maxLength) {
        if (required(field, value).isBlank()) {
            throw new InvalidValueException(field, "must not be blank");
        }
        return maxLength(field, value, maxLength);
    }

    public static String maxLength(String field, String value, int maxLength) {
        if (value != null && value.length() > maxLength) {
            throw new InvalidValueException(field, "must have at most " + maxLength + " characters");
        }
        return value;
    }
}
