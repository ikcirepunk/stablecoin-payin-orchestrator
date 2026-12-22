package co.tumipay.payin.infrastructure.adapter.in.worker;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Las pruebas desactivan la programación para ejecutar cada paso cuando lo necesitan. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnBooleanProperty("payin.workers.enabled")
class WorkerConfiguration {
}
