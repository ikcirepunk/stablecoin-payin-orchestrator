package co.tumipay.payin.domain.payin.model;

import co.tumipay.payin.domain.shared.Check;
import co.tumipay.payin.domain.shared.exception.InvalidValueException;
import java.net.URI;
import java.net.URISyntaxException;

public record WebhookUrl(String value) {

    public WebhookUrl {
        Check.text("webhook_url", value, 2048);
        URI uri = parse(value);
        boolean valid = "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null;
        if (!valid) {
            throw new InvalidValueException("webhook_url", "must be an absolute HTTPS URL without credentials");
        }
    }

    private static URI parse(String value) {
        try {
            return new URI(value);
        } catch (URISyntaxException e) {
            throw new InvalidValueException("webhook_url", "is not a valid URL");
        }
    }
}
