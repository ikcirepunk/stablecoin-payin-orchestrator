package co.tumipay.payin.application.command.custodyevent;

import co.tumipay.payin.application.command.custodyevent.port.CustodyEventInbox;
import co.tumipay.payin.application.shared.CommandHandler;
import java.time.Clock;

/** Solo guarda: el proveedor recibe su respuesta sin esperar el procesamiento. */
public final class ReceiveCustodyEventHandler implements CommandHandler<ReceiveCustodyEventCommand, Boolean> {

    private final CustodyEventInbox inbox;
    private final Clock clock;

    public ReceiveCustodyEventHandler(CustodyEventInbox inbox, Clock clock) {
        this.inbox = inbox;
        this.clock = clock;
    }

    @Override
    public Class<ReceiveCustodyEventCommand> commandType() {
        return ReceiveCustodyEventCommand.class;
    }

    @Override
    public Boolean handle(ReceiveCustodyEventCommand command) {
        return inbox.store(command.event(), command.rawPayload(), command.correlationId(), clock.instant());
    }
}
