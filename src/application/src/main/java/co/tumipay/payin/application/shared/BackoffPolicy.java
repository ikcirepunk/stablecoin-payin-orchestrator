package co.tumipay.payin.application.shared;

import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;

/** Espera exponencial con variación aleatoria, para que muchos fallos simultáneos no reintenten a la vez. */
public record BackoffPolicy(Duration initialDelay, Duration maxDelay, int maxAttempts) {

    private static final int MAX_DOUBLINGS = 30;

    public BackoffPolicy {
        if (!initialDelay.isPositive() || initialDelay.compareTo(maxDelay) > 0 || maxAttempts < 1) {
            throw new IllegalArgumentException("Backoff needs a positive delay within its maximum and at least one attempt");
        }
    }

    public boolean isExhausted(int attempts) {
        return attempts >= maxAttempts;
    }

    /** @return una espera entre la mitad y el total del valor exponencial */
    public Duration delayAfter(int attempts) {
        int doublings = Math.min(Math.max(attempts, 1) - 1, MAX_DOUBLINGS);
        long ceiling = Math.min(initialDelay.toMillis() << doublings, maxDelay.toMillis());
        return Duration.ofMillis(ThreadLocalRandom.current().nextLong(ceiling / 2, ceiling + 1));
    }
}
