package co.tumipay.payin.infrastructure.adapter.in.worker;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

class DrainTest {

    @Test
    void takesEveryPendingItemOnce() {
        Queue<Integer> pending = new ConcurrentLinkedQueue<>(IntStream.range(0, 50_000).boxed().toList());
        assertThat(Drain.inParallel(4, Mono.fromSupplier(pending::poll)).collectList().block())
                .hasSize(50_000).doesNotHaveDuplicates();
    }

    @Test
    void aFailureEndsTheCycleWithoutBreakingTheWorker() {
        assertThat(Drain.inParallel(2, Mono.<Integer>error(new IllegalStateException("database down")))
                .collectList().block()).isEmpty();
    }
}
