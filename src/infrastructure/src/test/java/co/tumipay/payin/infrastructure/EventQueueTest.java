package co.tumipay.payin.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import co.tumipay.payin.application.command.custodyevent.DispatchCustodyEventsCommand;
import co.tumipay.payin.infrastructure.messaging.CustodyEventsQueue;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.MessageListenerContainer;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.listener.RabbitListenerEndpointRegistry;
import org.springframework.beans.factory.annotation.Autowired;

/** Recorre RabbitMQ de verdad: el inbox publica y el listener procesa. */
class EventQueueTest extends FlowTest {

    @Autowired
    private RabbitListenerEndpointRegistry listeners;
    @Autowired
    private RabbitTemplate rabbit;
    @Autowired
    private AmqpAdmin admin;

    private Order order;
    private Event confirmed;

    @BeforeEach
    void setUp() {
        processPending();
        admin.initialize();
        admin.purgeQueue(CustodyEventsQueue.NAME);
        order = newOrder();
        confirmed = Event.detected(order, randomTxHash()).confirmations(REQUIRED);
    }

    @AfterEach
    void stopListening() {
        listener().stop();
    }

    private MessageListenerContainer listener() {
        return listeners.getListenerContainer(CustodyEventsQueue.NAME);
    }

    private int dispatch() {
        return commands.send(new DispatchCustodyEventsCommand());
    }

    private long queued() {
        return admin.getQueueInfo(CustodyEventsQueue.NAME).getMessageCount();
    }

    private void awaitSettled() {
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertStatus(order, "SETTLED", null));
    }

    @Test
    void aPaymentIsCreditedThroughTheQueue() {
        send(confirmed);
        assertThat(dispatch()).isOne();
        assertStatus(order, "AWAITING_PAYMENT", null);

        listener().start();
        awaitSettled();
        assertThat(entriesOf(order)).containsExactly("SETTLEMENT");
    }

    @Test
    void aMessageDeliveredTwiceCreditsOnce() {
        send(confirmed);
        dispatch();
        String id = jdbc.sql("SELECT id FROM custody_events WHERE provider_event_id = :id")
                .param("id", confirmed.id()).query(UUID.class).single().toString();
        for (int i = 0; i < 10; i++) {
            rabbit.convertAndSend(CustodyEventsQueue.NAME, id);
        }

        listener().start();
        awaitSettled();
        await().atMost(Duration.ofSeconds(20)).until(() -> queued() == 0);
        listener().stop();
        assertThat(entriesOf(order)).containsExactly("SETTLEMENT");
    }

    @Test
    void anUnreadableMessageDoesNotBlockTheOthers() {
        rabbit.convertAndSend(CustodyEventsQueue.NAME, "not-an-id");
        send(confirmed);
        dispatch();

        listener().start();
        awaitSettled();
    }

    @Test
    void aLostMessageIsPublishedAgainWhenItsReservationExpires() {
        send(confirmed);
        assertThat(dispatch()).isOne();
        admin.purgeQueue(CustodyEventsQueue.NAME);
        assertThat(dispatch()).as("still reserved").isZero();

        jdbc.sql("UPDATE custody_events SET next_attempt_at = now() - interval '1 minute' WHERE provider_event_id = :id")
                .param("id", confirmed.id()).update();
        assertThat(dispatch()).isOne();

        listener().start();
        awaitSettled();
    }
}
