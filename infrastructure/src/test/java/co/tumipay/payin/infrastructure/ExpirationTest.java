package co.tumipay.payin.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import co.tumipay.payin.application.command.expirepayins.ExpirePayinsCommand;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

class ExpirationTest extends FlowTest {

    private Order order;

    @BeforeEach
    void setUp() {
        processPending();
        order = newOrder();
    }

    /** Mueve la orden al pasado en lugar de esperar. */
    private Instant expired(Duration ago) {
        Instant expiresAt = Instant.now().minus(ago);
        jdbc.sql("UPDATE payin_orders SET created_at = :created, expires_at = :expires WHERE id = :id")
                .param("created", expiresAt.minus(Duration.ofHours(1)).atOffset(ZoneOffset.UTC))
                .param("expires", expiresAt.atOffset(ZoneOffset.UTC))
                .param("id", UUID.fromString(order.id()))
                .update();
        return expiresAt;
    }

    private boolean expire() {
        return commands.send(new ExpirePayinsCommand()).stream()
                .anyMatch(id -> id.value().equals(UUID.fromString(order.id())));
    }

    @Test
    void expiresAnUnpaidOrderOnce() {
        expired(Duration.ofMinutes(10));
        assertThat(expire()).isTrue();
        assertThat(expire()).isFalse();
        assertStatus(order, "EXPIRED", null);
    }

    @Test
    void waitsForTheGracePeriod() {
        Instant expiresAt = expired(Duration.ofMinutes(1));
        assertThat(expire()).isFalse();

        deliver(Event.detected(order, randomTxHash()).at(expiresAt.minusSeconds(5)).confirmations(REQUIRED));
        assertStatus(order, "SETTLED", null);
    }

    @Test
    void doesNotExpireAnOrderWithAPaymentInProgress() {
        deliver(Event.detected(order, randomTxHash()).at(expired(Duration.ofMinutes(10)).minusSeconds(5)));
        assertThat(expire()).isFalse();
        assertStatus(order, "DETECTED", null);
    }

    @Test
    void holdsAPaymentForAnExpiredOrder() {
        expired(Duration.ofMinutes(10));
        expire();
        deliver(Event.detected(order, randomTxHash()).confirmations(REQUIRED));
        assertStatus(order, "ON_HOLD", "LATE_PAYMENT");
        assertThat(entriesOf(order)).isEmpty();
    }

    @Test
    void failsAnOrderThatNeverGotAnAddress() {
        jdbc.sql("DELETE FROM deposit_addresses WHERE payin_id = :id").param("id", UUID.fromString(order.id())).update();
        jdbc.sql("UPDATE payin_orders SET status = 'CREATED' WHERE id = :id")
                .param("id", UUID.fromString(order.id())).update();
        expired(Duration.ofMinutes(10));
        assertThat(expire()).isTrue();
        assertStatus(order, "FAILED", "DEPOSIT_ADDRESS_UNAVAILABLE");
    }

    @RepeatedTest(3)
    void aPaymentRacingWithTheExpirationLeavesOneConsistentResult() throws Exception {
        Instant expiresAt = expired(Duration.ofMinutes(10));
        send(Event.detected(order, randomTxHash()).at(expiresAt.minusSeconds(5)).confirmations(REQUIRED));
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            pool.invokeAll(List.<Callable<Object>>of(this::processPending, this::expire));
        }
        processPending();

        String status = detail(order).get("status").asString();
        assertThat(status).isIn("SETTLED", "ON_HOLD");
        assertThat(entriesOf(order)).hasSize("SETTLED".equals(status) ? 1 : 0);
    }
}
