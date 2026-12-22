package co.tumipay.payin.infrastructure.adapter.out.custody;

import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** @param providers proveedor que atiende cada red */
@ConfigurationProperties("payin.custody")
record CustodyProperties(Map<String, String> providers, Resilience resilience) {

    /**
     * @param breakerWindow llamadas que se observan; con la mitad fallidas se deja de llamar al proveedor
     * @param breakerOpenDuration pausa antes de volver a probarlo
     */
    record Resilience(int maxAttempts, Duration retryDelay, int breakerWindow, Duration breakerOpenDuration) {
    }
}
