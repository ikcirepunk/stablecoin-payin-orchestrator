package co.tumipay.payin.domain.payin.model;

import co.tumipay.payin.domain.shared.exception.InvalidValueException;
import java.util.Locale;
import java.util.Set;

public record CountryCode(String value) {

    private static final Set<String> ISO_CODES = Set.of(Locale.getISOCountries());

    public CountryCode {
        if (value == null || !ISO_CODES.contains(value)) {
            throw new InvalidValueException("country", "must be an ISO 3166-1 alpha-2 code");
        }
    }
}
