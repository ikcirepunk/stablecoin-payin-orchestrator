package co.tumipay.payin.infrastructure.adapter.out.messaging;

import co.tumipay.payin.application.command.custodyevent.port.CustodyEventInbox.ReservedEvent;
import co.tumipay.payin.application.command.custodyevent.port.CustodyEventQueue;
import co.tumipay.payin.infrastructure.messaging.CustodyEventsQueue;
import java.time.Duration;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Solo viaja el identificador: el contenido del pago no sale de la base. */
@Component
class RabbitCustodyEventQueue implements CustodyEventQueue {

    private final RabbitTemplate rabbit;
    private final String expiration;

    RabbitCustodyEventQueue(RabbitTemplate rabbit, @Value("${payin.event-lease}") Duration lease) {
        this.rabbit = rabbit;
        this.expiration = String.valueOf(lease.toMillis());
    }

    @Override
    public void publish(ReservedEvent event) {
        rabbit.convertAndSend(
                CustodyEventsQueue.NAME, event.id().toString(), message -> withHeaders(message, event));
    }

    /** El mensaje vence con su reserva; si no, cada nueva publicación se acumularía con las anteriores. */
    private Message withHeaders(Message message, ReservedEvent event) {
        message.getMessageProperties().setExpiration(expiration);
        message.getMessageProperties().setCorrelationId(event.correlationId());
        return message;
    }
}
