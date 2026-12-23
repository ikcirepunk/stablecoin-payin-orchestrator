package co.tumipay.payin.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import co.tumipay.payin.application.command.notifymerchant.DeliverNotificationCommand;
import co.tumipay.payin.application.command.notifymerchant.DeliveryAttempt;
import co.tumipay.payin.application.command.notifymerchant.DeliveryAttempt.Outcome;
import co.tumipay.payin.domain.ledger.port.LedgerRepository;
import co.tumipay.payin.infrastructure.security.HmacSignature;
import co.tumipay.payin.infrastructure.security.MerchantSigningSecret;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.AopTestUtils;
import tools.jackson.databind.JsonNode;

class NotificationTest extends FlowTest {

    private static final String MASTER_SECRET = "test-only-notification-secret-000001";

    private record Received(String eventId, String timestamp, String signature, byte[] body) {
    }

    private final List<Received> received = new CopyOnWriteArrayList<>();
    private volatile int responseStatus = 204;
    private volatile long responseDelayMillis;
    private HttpServer merchantServer;
    private Order order;

    @BeforeEach
    void setUp() throws IOException {
        processPending();
        jdbc.sql("UPDATE outbox_messages SET status = 'DELIVERED' WHERE status = 'PENDING'").update();
        merchantServer = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        merchantServer.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        merchantServer.createContext("/hook", this::receive);
        merchantServer.start();
        order = newOrder();
    }

    @AfterEach
    void stopServer() {
        merchantServer.stop(0);
    }

    private void receive(HttpExchange exchange) throws IOException {
        received.add(new Received(
                exchange.getRequestHeaders().getFirst("X-Event-Id"),
                exchange.getRequestHeaders().getFirst("X-Timestamp"),
                exchange.getRequestHeaders().getFirst("X-Signature"),
                exchange.getRequestBody().readAllBytes()));
        try {
            Thread.sleep(responseDelayMillis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (responseStatus == 302) {
            exchange.getResponseHeaders().add("Location", "/hook");
        }
        exchange.sendResponseHeaders(responseStatus, -1);
        exchange.close();
    }

    /** El dominio solo acepta HTTPS; el servidor de prueba no lo ofrece, así que la URL se cambia en la base. */
    private void pointToTestServer() {
        jdbc.sql("UPDATE payin_orders SET webhook_url = :url WHERE id = :id")
                .param("url", "http://localhost:" + merchantServer.getAddress().getPort() + "/hook")
                .param("id", UUID.fromString(order.id())).update();
    }

    private List<DeliveryAttempt> deliverNotifications() {
        List<DeliveryAttempt> attempts = new ArrayList<>();
        Optional<DeliveryAttempt> next;
        while ((next = commands.send(new DeliverNotificationCommand())).isPresent()) {
            attempts.add(next.get());
        }
        return attempts;
    }

    private void makeRetriesDue() {
        jdbc.sql("UPDATE outbox_messages SET next_attempt_at = now() - interval '1 minute' WHERE status = 'PENDING'").update();
    }

    private List<String> outboxStatuses() {
        return jdbc.sql("SELECT status FROM outbox_messages WHERE payin_id = :id ORDER BY (payload->>'sequence')::int")
                .param("id", UUID.fromString(order.id())).query(String.class).list();
    }

    @Test
    void notifiesEveryStatusChangeWithAVerifiableSignature() {
        Event payment = Event.detected(order, randomTxHash()).confirmations(REQUIRED);
        deliver(payment);
        pointToTestServer();
        assertThat(deliverNotifications()).extracting(DeliveryAttempt::outcome).containsOnly(Outcome.DELIVERED);

        List<JsonNode> bodies = received.stream().map(it -> json.readTree(it.body())).toList();
        assertThat(bodies).extracting(it -> it.get("sequence").asInt() + " " + it.get("status").asString())
                .containsExactlyInAnyOrder("2 AWAITING_PAYMENT", "3 DETECTED", "4 CONFIRMED", "5 SETTLED");
        String secret = MerchantSigningSecret.derive(MASTER_SECRET, order.merchant().id());
        assertThat(received).allSatisfy(it -> {
            assertThat(HmacSignature.matches(it.signature(), secret, it.timestamp(), it.body())).isTrue();
            assertThat(json.readTree(it.body()).get("event_id").asString()).isEqualTo(it.eventId());
        });
        JsonNode detected = bodies.stream()
                .filter(it -> it.get("status").asString().equals("DETECTED")).findFirst().orElseThrow();
        assertThat(detected.get("tx_hash").asString()).isEqualTo(payment.txHash());
        assertThat(detected.get("expected_amount").isString()).isTrue();
        assertThat(detected.toString()).doesNotContain("1000000001", "Ada", "ada@example.com");
        assertThat(deliverNotifications()).isEmpty();
    }

    @Test
    void retriesTheSameMessageUntilTheMerchantAnswers() {
        pointToTestServer();
        responseStatus = 503;
        assertThat(deliverNotifications()).singleElement().satisfies(attempt -> {
            assertThat(attempt.outcome()).isEqualTo(Outcome.RETRY_SCHEDULED);
            assertThat(attempt.error()).isEqualTo("HTTP 503");
        });

        responseStatus = 200;
        makeRetriesDue();
        assertThat(deliverNotifications()).extracting(DeliveryAttempt::outcome).containsExactly(Outcome.DELIVERED);
        assertThat(received).hasSize(2);
        assertThat(received.get(1).eventId()).isEqualTo(received.get(0).eventId());
        assertThat(received.get(1).body()).isEqualTo(received.get(0).body());
    }

    @Test
    void stopsAfterTheMaximumNumberOfAttempts() {
        pointToTestServer();
        responseStatus = 500;
        List<Outcome> outcomes = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            deliverNotifications().forEach(attempt -> outcomes.add(attempt.outcome()));
            makeRetriesDue();
        }
        assertThat(outcomes).containsExactly(Outcome.RETRY_SCHEDULED, Outcome.RETRY_SCHEDULED, Outcome.FAILED);
        assertThat(outboxStatuses()).containsExactly("FAILED");
    }

    @Test
    void doesNotFollowRedirectsNorWaitForever() {
        pointToTestServer();
        responseStatus = 302;
        assertThat(deliverNotifications()).extracting(DeliveryAttempt::error).containsExactly("HTTP 302");
        assertThat(received).hasSize(1);

        responseDelayMillis = 1500;
        makeRetriesDue();
        assertThat(deliverNotifications()).singleElement()
                .satisfies(it -> assertThat(it.outcome()).isEqualTo(Outcome.RETRY_SCHEDULED));
    }

    @Test
    void severalWorkersDeliverEachMessageOnce() throws Exception {
        deliver(Event.detected(order, randomTxHash()).confirmations(REQUIRED));
        pointToTestServer();
        List<DeliveryAttempt> attempts = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(6)) {
            Callable<List<DeliveryAttempt>> worker = this::deliverNotifications;
            for (var result : pool.invokeAll(List.of(worker, worker, worker, worker, worker, worker))) {
                attempts.addAll(result.get());
            }
        }
        assertThat(attempts).extracting(DeliveryAttempt::error).containsOnlyNulls();
        assertThat(received).hasSize(4).extracting(Received::eventId).doesNotHaveDuplicates();
    }

    @Test
    void aRolledBackChangeLeavesNoNotification() {
        LedgerRepository spy = AopTestUtils.getUltimateTargetObject(ledger);
        doThrow(new IllegalStateException("ledger down")).when(spy).append(any());
        deliver(Event.detected(order, randomTxHash()).confirmations(REQUIRED));
        assertThat(outboxStatuses()).hasSize(1);
    }
}
