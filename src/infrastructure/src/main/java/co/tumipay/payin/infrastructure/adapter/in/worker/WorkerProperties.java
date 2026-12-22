package co.tumipay.payin.infrastructure.adapter.in.worker;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** @param concurrency tareas simultáneas de cada proceso en segundo plano */
@ConfigurationProperties("payin.workers")
record WorkerProperties(boolean enabled, int concurrency, Duration pollInterval, Duration expirationInterval) {
}
