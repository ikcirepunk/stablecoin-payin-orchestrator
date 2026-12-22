package co.tumipay.payin.infrastructure.adapter.out.notification;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.Assert;

/**
 * @param signingSecret secreto maestro del que se deriva el de cada comercio
 * @param requestTimeout límite de todo el envío, incluida la respuesta
 * @param allowPrivateAddresses solo para pruebas: permite avisar a direcciones internas
 */
@ConfigurationProperties("payin.notifications")
record NotificationProperties(
        String signingSecret, Duration connectTimeout, Duration requestTimeout, boolean allowPrivateAddresses) {

    private static final int MIN_SECRET_LENGTH = 32;

    NotificationProperties {
        Assert.isTrue(
                signingSecret != null && signingSecret.length() >= MIN_SECRET_LENGTH,
                () -> "The notification signing secret must have at least " + MIN_SECRET_LENGTH + " characters");
    }

    @Override
    public String toString() {
        return "NotificationProperties[connectTimeout=" + connectTimeout + ", requestTimeout=" + requestTimeout + "]";
    }
}
