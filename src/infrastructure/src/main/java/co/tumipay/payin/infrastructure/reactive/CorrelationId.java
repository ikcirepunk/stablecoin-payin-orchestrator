package co.tumipay.payin.infrastructure.reactive;

import io.micrometer.context.ContextRegistry;
import org.slf4j.MDC;
import org.springframework.context.annotation.Configuration;

/** Un flujo reactivo cambia de hilo; esto hace que el identificador lo siga y aparezca en todos sus logs. */
@Configuration(proxyBeanMethods = false)
public class CorrelationId {

    public static final String KEY = "correlation_id";

    CorrelationId() {
        ContextRegistry.getInstance().registerThreadLocalAccessor(
                KEY, () -> MDC.get(KEY), value -> MDC.put(KEY, value), () -> MDC.remove(KEY));
    }
}
