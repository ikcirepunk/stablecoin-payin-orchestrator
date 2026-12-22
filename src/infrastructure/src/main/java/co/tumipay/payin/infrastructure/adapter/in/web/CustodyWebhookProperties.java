package co.tumipay.payin.infrastructure.adapter.in.web;

import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.Assert;

/** @param secrets secreto de firma de cada proveedor */
@ConfigurationProperties("payin.custody-webhook")
record CustodyWebhookProperties(Duration tolerance, Map<String, String> secrets) {

    private static final int MIN_SECRET_LENGTH = 32;

    CustodyWebhookProperties {
        Assert.notEmpty(secrets, "At least one custody webhook secret is required");
        secrets.forEach((provider, secret) -> Assert.isTrue(
                secret != null && secret.length() >= MIN_SECRET_LENGTH,
                () -> "The webhook secret of '" + provider + "' must have at least " + MIN_SECRET_LENGTH + " characters"));
    }

    @Override
    public String toString() {
        return "CustodyWebhookProperties[providers=" + secrets.keySet() + "]";
    }
}
