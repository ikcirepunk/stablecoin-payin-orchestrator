package co.tumipay.payin.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import co.tumipay.payin.application.command.custodyevent.ProcessCustodyEventCommand;
import co.tumipay.payin.application.command.custodyevent.ProcessedCustodyEvent;
import co.tumipay.payin.application.shared.CommandBus;
import co.tumipay.payin.infrastructure.security.HmacSignature;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Recorre el servicio por sus entradas reales: crea órdenes por HTTP y envía eventos firmados. */
public abstract class FlowTest extends IntegrationTest {

    protected static final String WEBHOOK_SECRET = "test-only-custody-webhook-secret-0001";
    protected static final int REQUIRED = 64;

    @Autowired
    protected MockMvcTester mvc;
    @Autowired
    protected JsonMapper json;
    @Autowired
    protected CommandBus commands;

    protected record Order(TestMerchant merchant, String id, String address) {
    }

    protected Order newOrder() {
        return newOrder(newMerchant(), "ETHEREUM", "1000000");
    }

    protected Order newOrder(TestMerchant merchant, String network, String amount) {
        String reference = UUID.randomUUID().toString();
        MvcTestResult result = mvc.post().uri("/v1/payins")
                .header("X-Api-Key", merchant.apiKey())
                .header("Idempotency-Key", reference)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"merchant_order_id": "%s", "expected_amount": "%s", "asset": "USDC", "network": "%s",
                         "country": "CO", "webhook_url": "https://merchant.example/hook",
                         "payer": {"document_type": "CC", "document_number": "1000000001",
                                   "full_name": "Ada Prueba", "email": "ada@example.com"}}
                        """.formatted(reference, amount, network))
                .exchange();
        assertThat(result).hasStatus(201);
        JsonNode data = body(result).get("data");
        return new Order(merchant, data.get("payin_id").asString(), data.get("deposit_address").asString());
    }

    protected static String randomTxHash() {
        return "0x" + (UUID.randomUUID().toString() + UUID.randomUUID()).replace("-", "");
    }

    /** Evento válido por el monto esperado; cada prueba cambia solo lo que le interesa. */
    protected record Event(
            String id, String type, String network, String txHash, String to, String asset, String amount,
            int confirmations, Instant at) {

        public static Event detected(Order order, String txHash) {
            return new Event(
                    UUID.randomUUID().toString(), "TRANSFER_DETECTED", "ETHEREUM", txHash, order.address(), "USDC",
                    "1000000", 1, Instant.now());
        }

        public Event confirmations(int value) {
            return new Event(newId(), "CONFIRMATIONS_UPDATED", network, txHash, to, asset, amount, value, at);
        }

        public Event reorged() {
            return new Event(newId(), "TRANSFER_REORGED", network, txHash, to, asset, amount, 0, at.plusSeconds(30));
        }

        public Event amount(String value) {
            return new Event(newId(), type, network, txHash, to, asset, value, confirmations, at);
        }

        public Event to(String value) {
            return new Event(newId(), type, network, txHash, value, asset, amount, confirmations, at);
        }

        public Event asset(String value) {
            return new Event(newId(), type, network, txHash, to, value, amount, confirmations, at);
        }

        public Event network(String value) {
            return new Event(newId(), type, value, txHash, to, asset, amount, confirmations, at);
        }

        public Event at(Instant value) {
            return new Event(newId(), type, network, txHash, to, asset, amount, confirmations, value);
        }

        private static String newId() {
            return UUID.randomUUID().toString();
        }

        public String toJson() {
            String from = "STELLAR".equals(network) ? "G" + "B".repeat(55) : "0x" + "b".repeat(40);
            return """
                    {"event_id": "%s", "event_type": "%s", "network": "%s", "tx_hash": "%s", "log_index": 0,
                     "from_address": "%s", "to_address": "%s", "asset": "%s", "amount": "%s",
                     "block_number": 100, "confirmations": %d, "occurred_at": "%s"}
                    """.formatted(id, type, network, txHash, from, to, asset, amount, confirmations, at);
        }
    }

    protected MvcTestResult send(Event event) {
        String timestamp = String.valueOf(Instant.now().getEpochSecond());
        String content = event.toJson();
        return post(content, timestamp, sign(timestamp, content));
    }

    protected static String sign(String timestamp, String content) {
        return HmacSignature.sign(WEBHOOK_SECRET, timestamp, content.getBytes(StandardCharsets.UTF_8));
    }

    protected MvcTestResult post(String content, String timestamp, String signature) {
        return mvc.post().uri("/v1/webhooks/custody/simulated")
                .header("X-Timestamp", timestamp)
                .header("X-Signature", signature)
                .contentType(MediaType.APPLICATION_JSON)
                .content(content)
                .exchange();
    }

    /** Envía los eventos en ese orden y procesa todo lo pendiente. */
    protected List<ProcessedCustodyEvent> deliver(Event... events) {
        for (Event event : events) {
            assertThat(send(event)).hasStatus(202);
        }
        return processPending();
    }

    protected List<ProcessedCustodyEvent> processPending() {
        List<ProcessedCustodyEvent> results = new ArrayList<>();
        Optional<ProcessedCustodyEvent> next;
        while ((next = commands.send(new ProcessCustodyEventCommand())).isPresent()) {
            results.add(next.get());
        }
        return results;
    }

    protected JsonNode detail(Order order) {
        return body(mvc.get().uri("/v1/payins/{id}", order.id())
                .header("X-Api-Key", order.merchant().apiKey()).exchange()).get("data");
    }

    protected void assertStatus(Order order, String status, String reason) {
        JsonNode detail = detail(order);
        assertThat(detail.get("status").asString()).isEqualTo(status);
        assertThat(detail.get("status_reason").isNull() ? null : detail.get("status_reason").asString())
                .isEqualTo(reason);
    }

    protected JsonNode body(MvcTestResult result) {
        try {
            return json.readTree(result.getResponse().getContentAsString());
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    protected List<String> entriesOf(Order order) {
        return jdbc.sql("SELECT entry_type FROM journal_entries WHERE payin_id = :id ORDER BY created_at, entry_type DESC")
                .param("id", UUID.fromString(order.id())).query(String.class).list();
    }

    /** Créditos menos débitos de las cuentas de saldo del comercio. */
    protected long creditedTo(TestMerchant merchant) {
        return jdbc.sql("""
                        SELECT coalesce(sum(CASE l.direction WHEN 'CREDIT' THEN l.amount ELSE -l.amount END), 0)
                          FROM journal_lines l JOIN ledger_accounts a ON a.id = l.account_id
                         WHERE a.merchant_id = :id
                        """).param("id", merchant.id().value()).query(Long.class).single();
    }
}
