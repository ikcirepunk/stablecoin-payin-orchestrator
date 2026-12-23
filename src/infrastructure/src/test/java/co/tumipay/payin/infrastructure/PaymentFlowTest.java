package co.tumipay.payin.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

import co.tumipay.payin.application.command.custodyevent.ProcessedCustodyEvent;
import co.tumipay.payin.application.command.custodyevent.ProcessedCustodyEvent.Outcome;
import co.tumipay.payin.domain.ledger.port.LedgerRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.util.AopTestUtils;

class PaymentFlowTest extends FlowTest {

    private Order order;
    private Event detected;

    @BeforeEach
    void setUp() {
        processPending();
        order = newOrder();
        detected = Event.detected(order, randomTxHash());
    }

    private void assertCredited(long amount, String... entries) {
        assertThat(entriesOf(order)).containsExactly(entries);
        assertThat(creditedTo(order.merchant())).isEqualTo(amount);
    }

    @Test
    void followsAPaymentUntilItIsCredited() {
        deliver(detected);
        assertStatus(order, "DETECTED", null);
        assertCredited(0);

        deliver(detected.confirmations(REQUIRED - 1));
        assertStatus(order, "DETECTED", null);

        deliver(detected.confirmations(REQUIRED));
        assertStatus(order, "SETTLED", null);
        assertCredited(1_000_000, "SETTLEMENT");
        assertThat(detail(order).get("status_history").valueStream().map(step -> step.get("to").asString()))
                .containsExactly("CREATED", "AWAITING_PAYMENT", "DETECTED", "CONFIRMED", "SETTLED");
        assertThat(detail(order).get("transactions").get(0).get("confirmations").asInt()).isEqualTo(REQUIRED);
    }

    @Test
    void aDuplicatedEventCreditsOnce() {
        Event confirmed = detected.confirmations(REQUIRED);
        deliver(confirmed, confirmed);
        deliver(confirmed);
        deliver(detected.confirmations(REQUIRED + 10));
        assertCredited(1_000_000, "SETTLEMENT");
    }

    @Test
    void toleratesConfirmationsBeforeTheDetection() {
        deliver(detected.confirmations(5), detected);
        assertStatus(order, "DETECTED", null);
        assertThat(detail(order).get("transactions").get(0).get("confirmations").asInt()).isEqualTo(5);

        deliver(detected.confirmations(REQUIRED), detected.confirmations(6));
        assertCredited(1_000_000, "SETTLEMENT");
    }

    @Test
    void ignoresADetectionThatArrivesAfterItsReorg() {
        deliver(detected.reorged(), detected);
        assertStatus(order, "AWAITING_PAYMENT", null);
        assertCredited(0);
    }

    @Test
    void waitsForAnotherPaymentAfterAReorgBeforeCrediting() {
        deliver(detected, detected.reorged());
        assertStatus(order, "AWAITING_PAYMENT", null);

        deliver(Event.detected(order, randomTxHash()).confirmations(REQUIRED));
        assertStatus(order, "SETTLED", null);
        assertCredited(1_000_000, "SETTLEMENT");
    }

    @Test
    void reversesTheCreditAfterALateReorg() {
        deliver(detected.confirmations(REQUIRED));
        deliver(detected.reorged(), detected.reorged());

        assertStatus(order, "ON_HOLD", "REORG_AFTER_SETTLEMENT");
        assertCredited(0, "SETTLEMENT", "REVERSAL");
    }

    @ParameterizedTest
    @CsvSource({"999999, UNDERPAID", "1000001, OVERPAID"})
    void holdsAPaymentWithAnotherAmount(String amount, String reason) {
        deliver(detected.amount(amount).confirmations(REQUIRED));
        assertStatus(order, "ON_HOLD", reason);
        assertCredited(0);
    }

    @Test
    void holdsAPaymentMadeAfterTheDeadline() {
        deliver(detected.at(Instant.now().plus(Duration.ofHours(2))).confirmations(REQUIRED));
        assertStatus(order, "ON_HOLD", "LATE_PAYMENT");
        assertCredited(0);
    }

    @Test
    void recognizesTheTokenByItsContractRegardlessOfCase() {
        deliver(detected.asset("0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48").confirmations(REQUIRED));
        assertStatus(order, "SETTLED", null);
    }

    @Test
    void ignoresTransfersThatDoNotBelongToTheOrder() {
        assertThat(deliver(
                detected.asset("0x" + "f".repeat(40)),
                detected.asset("USDT"),
                detected.to("0x" + "d".repeat(40)),
                detected.network("SOLANA")))
                .extracting(ProcessedCustodyEvent::outcome).containsOnly(Outcome.UNMATCHED).hasSize(4);
        assertStatus(order, "AWAITING_PAYMENT", null);
    }

    @Test
    void aBrokenEventFailsWithoutBlockingTheOthers() {
        deliver(detected);
        assertThat(deliver(detected.amount("7"), detected.confirmations(REQUIRED)))
                .extracting(ProcessedCustodyEvent::outcome).containsExactlyInAnyOrder(Outcome.FAILED, Outcome.APPLIED);
        assertCredited(1_000_000, "SETTLEMENT");
    }

    @Test
    void savesNothingWhenTheLedgerFailsAndCreditsOnTheRetry() {
        LedgerRepository spy = AopTestUtils.getUltimateTargetObject(ledger);
        doThrow(new IllegalStateException("ledger down")).when(spy).append(any());
        Event confirmed = detected.confirmations(REQUIRED);

        assertThat(deliver(confirmed)).extracting(ProcessedCustodyEvent::outcome).containsExactly(Outcome.RETRY_SCHEDULED);
        assertStatus(order, "AWAITING_PAYMENT", null);
        assertThat(detail(order).get("transactions").isEmpty()).isTrue();

        reset(spy);
        jdbc.sql("UPDATE custody_events SET next_attempt_at = now() - interval '1 minute' WHERE provider_event_id = :id")
                .param("id", confirmed.id()).update();
        processPending();
        assertStatus(order, "SETTLED", null);
        assertCredited(1_000_000, "SETTLEMENT");
    }

    @RepeatedTest(5)
    void concurrentConfirmationsCreditOnce() throws Exception {
        int workers = 8;
        int events = 24;
        for (int i = 0; i < events; i++) {
            send(detected.confirmations(REQUIRED + i));
        }
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(workers)) {
            for (int i = 0; i < workers; i++) {
                pool.submit(() -> {
                    start.await();
                    return processPending();
                });
            }
            start.countDown();
        }
        processPending();

        assertStatus(order, "SETTLED", null);
        assertCredited(1_000_000, "SETTLEMENT");
        assertThat(jdbc.sql("SELECT count(*) FROM custody_events WHERE tx_hash = :hash AND status = 'PROCESSED'")
                .param("hash", detected.txHash()).query(Integer.class).single()).isEqualTo(events);
    }

    @Test
    void keepsNetworksWithDifferentDecimalsApart() {
        Order stellar = newOrder(order.merchant(), "STELLAR", "10000000");
        Event payment = Event.detected(stellar, randomTxHash()).network("STELLAR").amount("10000000");
        deliver(detected.confirmations(REQUIRED), payment.confirmations(1));

        assertStatus(stellar, "SETTLED", null);
        assertThat(jdbc.sql("SELECT count(*) FROM ledger_accounts WHERE merchant_id = :id")
                .param("id", order.merchant().id().value()).query(Integer.class).single()).isEqualTo(2);
    }
}
