package co.tumipay.payin.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

class CustodyWebhookTest extends FlowTest {

    private final String now = String.valueOf(Instant.now().getEpochSecond());

    private Event anyEvent() {
        return new Event(
                java.util.UUID.randomUUID().toString(), "TRANSFER_DETECTED", "ETHEREUM", randomTxHash(),
                "0x" + "c".repeat(40), "USDC", "5", 1, Instant.now());
    }

    private boolean isStored(Event event) {
        return jdbc.sql("SELECT count(*) FROM custody_events WHERE provider_event_id = :id")
                .param("id", event.id()).query(Long.class).single() > 0;
    }

    private void assertRejected(MvcTestResult result, int status, String code) {
        assertThat(result).hasStatus(status);
        assertThat(body(result).get("code").asString()).isEqualTo(code);
    }

    @Test
    void storesASignedEventWithoutProcessingIt() {
        Event event = anyEvent();
        MvcTestResult result = send(event);

        assertThat(result).hasStatus(202);
        assertThat(body(result).get("data").get("duplicate").asBoolean()).isFalse();
        assertThat(jdbc.sql("SELECT status FROM custody_events WHERE provider_event_id = :id")
                .param("id", event.id()).query(String.class).single()).isEqualTo("PENDING");
    }

    @Test
    void acceptsADuplicateWithoutStoringItAgain() {
        Event event = anyEvent();
        send(event);
        MvcTestResult repeated = send(event);

        assertThat(repeated).hasStatus(202);
        assertThat(body(repeated).get("data").get("duplicate").asBoolean()).isTrue();
        assertThat(jdbc.sql("SELECT count(*) FROM custody_events WHERE provider_event_id = :id")
                .param("id", event.id()).query(Long.class).single()).isOne();
    }

    @Test
    void rejectsAnythingNotSignedByTheProvider() {
        Event event = anyEvent();
        String content = event.toJson();
        String signature = sign(now, content);

        assertRejected(post(content, now, "sha256=" + "0".repeat(64)), 401, "201");
        assertRejected(post(content.replace("\"5\"", "\"500\""), now, signature), 401, "201");
        assertRejected(post(content, String.valueOf(Long.parseLong(now) - 1), signature), 401, "201");
        assertRejected(post(content, "not-a-number", signature), 401, "201");
        assertRejected(mvc.post().uri("/v1/webhooks/custody/simulated")
                .contentType(MediaType.APPLICATION_JSON).content(content).exchange(), 401, "201");
        assertRejected(mvc.post().uri("/v1/webhooks/custody/unknown")
                .header("X-Timestamp", now).header("X-Signature", signature)
                .contentType(MediaType.APPLICATION_JSON).content(content).exchange(), 401, "201");
        assertThat(isStored(event)).isFalse();
    }

    @Test
    void rejectsAnOldMessageEvenWithAValidSignature() {
        String old = String.valueOf(Instant.now().minus(Duration.ofMinutes(6)).getEpochSecond());
        String content = anyEvent().toJson();
        assertRejected(post(content, old, sign(old, content)), 401, "201");
    }

    @ParameterizedTest
    @CsvSource({
        "TRANSFER_DETECTED, OTHER, event_type", "0x, zz, tx_hash", "\"5\", \"1.5\", amount",
        "\"log_index\": 0, \"log_index\": -1, log_index", "\"USDC\", \"\", asset"})
    void reportsTheInvalidField(String original, String replacement, String field) {
        Event event = anyEvent();
        String content = event.toJson().replaceFirst(original, replacement);
        MvcTestResult result = post(content, now, sign(now, content));

        assertRejected(result, 400, "100");
        assertThat(body(result).get("data").get("errors").get(0).get("field").asString()).isEqualTo(field);
        assertThat(isStored(event)).isFalse();
    }

    @Test
    void rejectsUnreadableOrOversizedBodies() {
        assertRejected(post("{", now, sign(now, "{")), 400, "101");
        assertRejected(post("null", now, sign(now, "null")), 400, "101");
        String huge = "x".repeat(64 * 1024 + 1);
        assertRejected(post(huge, now, sign(now, huge)), 413, "106");
    }
}
