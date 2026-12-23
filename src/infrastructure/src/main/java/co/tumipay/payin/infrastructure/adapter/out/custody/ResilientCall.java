package co.tumipay.payin.infrastructure.adapter.out.custody;

import co.tumipay.payin.domain.custody.exception.CustodyRejectedException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.core.IntervalFunction;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import java.util.function.Supplier;

/**
 * Reintento y circuit breaker de un proveedor. Reintentar es seguro porque el identificador de la orden viaja
 * como clave de idempotencia. Un rechazo es una respuesta válida: ni se reintenta ni cuenta como caída.
 */
final class ResilientCall {

    private final CircuitBreaker breaker;
    private final Retry retry;

    ResilientCall(String provider, CustodyProperties.Resilience config) {
        breaker = CircuitBreaker.of(provider, CircuitBreakerConfig.custom()
                .slidingWindowSize(config.breakerWindow())
                .minimumNumberOfCalls(config.breakerWindow())
                .failureRateThreshold(50)
                .waitDurationInOpenState(config.breakerOpenDuration())
                .ignoreExceptions(CustodyRejectedException.class)
                .build());
        retry = Retry.of(provider, RetryConfig.custom()
                .maxAttempts(config.maxAttempts())
                .intervalFunction(IntervalFunction.ofExponentialRandomBackoff(config.retryDelay()))
                .ignoreExceptions(CustodyRejectedException.class, CallNotPermittedException.class)
                .build());
    }

    <T> T execute(Supplier<T> call) {
        return retry.executeSupplier(CircuitBreaker.decorateSupplier(breaker, call));
    }
}
