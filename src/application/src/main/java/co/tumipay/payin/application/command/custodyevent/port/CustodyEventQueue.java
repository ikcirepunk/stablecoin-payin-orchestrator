package co.tumipay.payin.application.command.custodyevent.port;

import co.tumipay.payin.application.command.custodyevent.port.CustodyEventInbox.ReservedEvent;

/** Reparte el trabajo. Un mensaje perdido o repetido no cambia el resultado: la verdad está en el inbox. */
public interface CustodyEventQueue {

    void publish(ReservedEvent event);
}
