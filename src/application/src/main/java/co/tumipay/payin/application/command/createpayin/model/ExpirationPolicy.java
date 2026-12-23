package co.tumipay.payin.application.command.createpayin.model;

import co.tumipay.payin.domain.shared.exception.InvalidValueException;
import java.time.Duration;
import java.time.Instant;

public record ExpirationPolicy(Duration defaultDuration, Duration maxDuration) {

    public ExpirationPolicy {
        if (!defaultDuration.isPositive() || defaultDuration.compareTo(maxDuration) > 0) {
            throw new IllegalArgumentException("The default expiration must be positive and within the maximum");
        }
    }

    public Instant expirationFor(Instant createdAt, Integer minutes) {
        Duration duration = minutes == null ? defaultDuration : Duration.ofMinutes(minutes);
        if (!duration.isPositive() || duration.compareTo(maxDuration) > 0) {
            throw new InvalidValueException(
                    "expires_in_minutes", "must be between 1 and " + maxDuration.toMinutes());
        }
        return createdAt.plus(duration);
    }
}
