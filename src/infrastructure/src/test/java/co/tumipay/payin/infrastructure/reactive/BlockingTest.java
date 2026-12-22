package co.tumipay.payin.infrastructure.reactive;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import reactor.core.Disposable;
import reactor.core.publisher.Hooks;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/** Comprueba que BlockHound está activo; sin esto, las demás pruebas podrían pasar aunque algo bloqueara. */
class BlockingTest {

    private static String slowCall() {
        try {
            Thread.sleep(5);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
        return "done";
    }

    @Test
    void blockingOnTheEventLoopIsDetected() {
        Mono<String> wrong = Mono.fromCallable(BlockingTest::slowCall).subscribeOn(Schedulers.parallel());
        assertThatThrownBy(() -> wrong.block(Duration.ofSeconds(5))).hasStackTraceContaining("Blocking call");
    }

    @Test
    void blockingWorkRunsOnItsOwnThreads() {
        Mono<String> right = Mono.just("event loop").publishOn(Schedulers.parallel())
                .flatMap(ignored -> Blocking.call(BlockingTest::slowCall));
        assertThat(right.block(Duration.ofSeconds(5))).isEqualTo("done");
    }

    @Test
    void errorsArriveUnwrapped() {
        Mono<String> failing = Blocking.call(() -> {
            throw new IllegalArgumentException("original");
        });
        assertThatThrownBy(() -> failing.block(Duration.ofSeconds(5)))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("original");
    }

    @Test
    void theCorrelationIdFollowsTheWork() {
        new CorrelationId();
        Hooks.enableAutomaticContextPropagation();
        Mono<String> logged = Mono.just("event loop").publishOn(Schedulers.parallel())
                .flatMap(ignored -> Blocking.call(() -> MDC.get(CorrelationId.KEY)))
                .contextWrite(context -> context.put(CorrelationId.KEY, "request-1"));
        assertThat(logged.block(Duration.ofSeconds(5))).isEqualTo("request-1");
    }

    /** El cliente puede desconectarse en plena transacción: interrumpirla rompería su conexión a la base. */
    @Test
    void cancellingDoesNotInterruptWorkInProgress() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch clientLeft = new CountDownLatch(1);
        CompletableFuture<String> outcome = new CompletableFuture<>();

        Disposable request = Blocking.call(() -> {
            started.countDown();
            try {
                clientLeft.await();
                outcome.complete("finished");
            } catch (InterruptedException e) {
                outcome.complete("interrupted");
            }
            return "done";
        }).subscribe();
        assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
        request.dispose();
        clientLeft.countDown();

        assertThat(outcome.get(5, TimeUnit.SECONDS)).isEqualTo("finished");
    }
}
