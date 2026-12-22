package co.tumipay.payin.infrastructure.adapter.in.worker;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Repite una tarea en varios hilos hasta que no quede trabajo. */
final class ConcurrentDrain {

    private static final Logger log = LoggerFactory.getLogger(ConcurrentDrain.class);

    private ConcurrentDrain() {
    }

    /** @param processNext devuelve false cuando no hay nada pendiente */
    static void run(int concurrency, BooleanSupplier processNext) {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < concurrency; i++) {
                executor.execute(() -> drain(processNext));
            }
        }
    }

    private static void drain(BooleanSupplier processNext) {
        try {
            while (!Thread.currentThread().isInterrupted() && processNext.getAsBoolean()) {
                Thread.onSpinWait();
            }
        } catch (RuntimeException e) {
            // Por ejemplo, la base no responde. El siguiente ciclo lo intenta de nuevo.
            log.error("Background work stopped until the next cycle", e);
        }
    }
}
