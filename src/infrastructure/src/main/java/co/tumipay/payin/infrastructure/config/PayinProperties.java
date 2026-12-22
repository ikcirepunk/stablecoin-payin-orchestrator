package co.tumipay.payin.infrastructure.config;

import co.tumipay.payin.application.shared.BackoffPolicy;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("payin")
record PayinProperties(
        Expiration expiration, Retry eventRetry, Duration eventLease, Retry notificationRetry,
        Duration notificationLease) {

    record Expiration(Duration defaultDuration, Duration maxDuration, Duration grace) {
    }

    record Retry(Duration initialDelay, Duration maxDelay, int maxAttempts) {

        BackoffPolicy toPolicy() {
            return new BackoffPolicy(initialDelay, maxDelay, maxAttempts);
        }
    }
}
