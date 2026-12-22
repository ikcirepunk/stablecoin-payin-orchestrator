package co.tumipay.payin.infrastructure.adapter.out.notification;

import co.tumipay.payin.application.command.notifymerchant.NotificationSender;
import co.tumipay.payin.application.command.notifymerchant.PendingNotification;
import co.tumipay.payin.infrastructure.security.HmacSignature;
import co.tumipay.payin.infrastructure.security.MerchantSigningSecret;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.stereotype.Component;

@Component
class HttpNotificationSender implements NotificationSender {

    private final NotificationProperties properties;
    private final Clock clock;
    private final HttpClient http;

    HttpNotificationSender(NotificationProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
        // Sin redirecciones: llevarían la notificación a una dirección que no se verificó.
        this.http = HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout())
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Override
    public Optional<String> send(PendingNotification notification) {
        URI uri = URI.create(notification.url());
        try {
            if (!properties.allowPrivateAddresses() && !PublicAddressGuard.isPublic(uri.getHost())) {
                return Optional.of("Destination address is not public");
            }
        } catch (UnknownHostException e) {
            return Optional.of("Unknown host");
        }
        return exchange(signedRequest(uri, notification));
    }

    private HttpRequest signedRequest(URI uri, PendingNotification notification) {
        byte[] body = notification.payload().getBytes(StandardCharsets.UTF_8);
        String timestamp = String.valueOf(clock.instant().getEpochSecond());
        String secret = MerchantSigningSecret.derive(properties.signingSecret(), notification.merchantId());
        return HttpRequest.newBuilder(uri)
                .timeout(properties.requestTimeout())
                .header("Content-Type", "application/json")
                .header("X-Event-Id", notification.id().toString())
                .header("X-Timestamp", timestamp)
                .header("X-Signature", HmacSignature.sign(secret, timestamp, body))
                .POST(BodyPublishers.ofByteArray(body))
                .build();
    }

    /** El límite propio de HttpClient termina al llegar los encabezados; este también cubre un cuerpo lento. */
    private Optional<String> exchange(HttpRequest request) {
        CompletableFuture<HttpResponse<Void>> exchange = http.sendAsync(request, BodyHandlers.discarding());
        try {
            int status = exchange.get(properties.requestTimeout().toMillis(), TimeUnit.MILLISECONDS).statusCode();
            return status >= 200 && status < 300 ? Optional.empty() : Optional.of("HTTP " + status);
        } catch (TimeoutException e) {
            exchange.cancel(true);
            return Optional.of("Timeout");
        } catch (ExecutionException e) {
            return Optional.of(e.getCause().getClass().getSimpleName());
        } catch (InterruptedException e) {
            exchange.cancel(true);
            Thread.currentThread().interrupt();
            return Optional.of("Interrupted");
        }
    }
}
