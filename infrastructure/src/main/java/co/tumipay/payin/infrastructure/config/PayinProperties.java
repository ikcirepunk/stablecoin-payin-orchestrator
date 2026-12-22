package co.tumipay.payin.infrastructure.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("payin")
record PayinProperties(Expiration expiration) {

    record Expiration(Duration defaultDuration, Duration maxDuration) {
    }
}
