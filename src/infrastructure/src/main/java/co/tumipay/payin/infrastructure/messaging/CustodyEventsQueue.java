package co.tumipay.payin.infrastructure.messaging;

import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** La cola que comparten quien publica y quien consume. Se crea sola al conectarse. */
@Configuration(proxyBeanMethods = false)
public class CustodyEventsQueue {

    public static final String NAME = "payin.custody-events";

    @Bean
    Queue custodyEvents() {
        return QueueBuilder.durable(NAME).build();
    }
}
