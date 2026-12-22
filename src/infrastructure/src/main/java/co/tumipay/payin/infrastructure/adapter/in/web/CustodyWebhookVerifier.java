package co.tumipay.payin.infrastructure.adapter.in.web;

import co.tumipay.payin.infrastructure.security.HmacSignature;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.ServerRequest;

@Component
class CustodyWebhookVerifier {

    private static final Pattern EPOCH_SECONDS = Pattern.compile("[0-9]{1,11}");

    private final CustodyWebhookProperties properties;
    private final Clock clock;

    CustodyWebhookVerifier(CustodyWebhookProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    /** No distingue la causa del rechazo, para no orientar a quien intente falsificar un evento. */
    void verify(ServerRequest request, byte[] body) {
        String provider = request.pathVariable("provider");
        String timestamp = request.headers().firstHeader("X-Timestamp");
        String signature = request.headers().firstHeader("X-Signature");
        String secret = properties.secrets().get(provider);
        boolean valid = secret != null
                && signature != null
                && timestamp != null
                && EPOCH_SECONDS.matcher(timestamp).matches()
                && isRecent(timestamp)
                && HmacSignature.matches(signature, secret, timestamp, body);
        if (!valid) {
            throw new ApiException(ApiError.INVALID_SIGNATURE, "Invalid webhook signature");
        }
    }

    private boolean isRecent(String timestamp) {
        Instant signedAt = Instant.ofEpochSecond(Long.parseLong(timestamp));
        return Duration.between(signedAt, clock.instant()).abs().compareTo(properties.tolerance()) <= 0;
    }
}
