package co.tumipay.payin.infrastructure.adapter.out.notification;

import co.tumipay.payin.application.command.notifymerchant.model.PendingNotification;
import co.tumipay.payin.application.command.notifymerchant.port.NotificationSender;
import co.tumipay.payin.infrastructure.security.HmacSignature;
import co.tumipay.payin.infrastructure.security.MerchantSigningSecret;
import io.netty.channel.ChannelOption;
import io.netty.resolver.DefaultAddressResolverGroup;
import java.net.URI;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Optional;
import java.util.concurrent.TimeoutException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;

@Component
class HttpNotificationSender implements NotificationSender {

    private final NotificationProperties properties;
    private final Clock clock;
    private final WebClient http;

    HttpNotificationSender(NotificationProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
        this.http = WebClient.builder().clientConnector(new ReactorClientHttpConnector(httpClient(properties))).build();
    }

    /**
     * No sigue redirecciones: llevarían la notificación a una dirección que no se verificó. Resuelve nombres con
     * la JVM, que recuerda la respuesta usada en esa verificación.
     */
    private static HttpClient httpClient(NotificationProperties properties) {
        return HttpClient.create()
                .followRedirect(false)
                .resolver(DefaultAddressResolverGroup.INSTANCE)
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, (int) properties.connectTimeout().toMillis());
    }

    /** El caso de uso espera el resultado para registrarlo, siempre fuera del event loop. */
    @Override
    public Optional<String> send(PendingNotification notification) {
        URI uri = URI.create(notification.url());
        return Mono.justOrEmpty(rejectionOf(uri))
                .switchIfEmpty(Mono.defer(() -> post(uri, notification)))
                .blockOptional();
    }

    /** Resuelve el nombre siempre aquí, en el hilo del worker: si la JVM no lo recordara, bloquearía el event loop. */
    private Optional<String> rejectionOf(URI uri) {
        try {
            boolean isPublic = PublicAddressGuard.isPublic(uri.getHost());
            return isPublic || properties.allowPrivateAddresses()
                    ? Optional.empty()
                    : Optional.of("Destination address is not public");
        } catch (UnknownHostException e) {
            return Optional.of("Unknown host");
        }
    }

    /** @return el motivo del fallo, o vacío si el comercio respondió 2xx dentro del límite de tiempo */
    private Mono<String> post(URI uri, PendingNotification notification) {
        byte[] body = notification.payload().getBytes(StandardCharsets.UTF_8);
        return http.post().uri(uri)
                .contentType(MediaType.APPLICATION_JSON)
                .headers(headers -> sign(headers, notification, body))
                .bodyValue(body)
                .exchangeToMono(response -> response.releaseBody().thenReturn(response.statusCode()))
                .timeout(properties.requestTimeout())
                .filter(status -> !status.is2xxSuccessful())
                .map(HttpNotificationSender::describe)
                .onErrorResume(TimeoutException.class, e -> Mono.just("Timeout"))
                .onErrorResume(WebClientRequestException.class, e -> Mono.just(describe(e)));
    }

    private void sign(HttpHeaders headers, PendingNotification notification, byte[] body) {
        String timestamp = String.valueOf(clock.instant().getEpochSecond());
        String secret = MerchantSigningSecret.derive(properties.signingSecret(), notification.merchantId());
        headers.set("X-Event-Id", notification.id().toString());
        headers.set("X-Timestamp", timestamp);
        headers.set("X-Signature", HmacSignature.sign(secret, timestamp, body));
    }

    private static String describe(HttpStatusCode status) {
        return "HTTP " + status.value();
    }

    /** Solo el tipo: el mensaje incluye la URL del comercio, que puede contener un token. */
    private static String describe(WebClientRequestException error) {
        return Optional.ofNullable(error.getCause()).orElse(error).getClass().getSimpleName();
    }
}
