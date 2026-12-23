package co.tumipay.payin.application.command.custodyevent;

import co.tumipay.payin.application.command.custodyevent.port.CustodyEventInbox;
import co.tumipay.payin.application.command.custodyevent.port.CustodyEventInbox.ReservedEvent;
import co.tumipay.payin.application.command.custodyevent.port.CustodyEventQueue;
import co.tumipay.payin.application.shared.CommandHandler;
import co.tumipay.payin.application.shared.TransactionRunner;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Pasa los eventos del inbox a la cola. Primero los reserva y después los publica, sin transacción abierta.
 * Si la cola no responde o el mensaje se pierde, la reserva vence y el evento se publica otra vez.
 */
public final class DispatchCustodyEventsHandler implements CommandHandler<DispatchCustodyEventsCommand, Integer> {

    private static final int BATCH_SIZE = 100;

    private final CustodyEventInbox inbox;
    private final CustodyEventQueue queue;
    private final TransactionRunner transactions;
    private final Duration lease;
    private final Clock clock;

    public DispatchCustodyEventsHandler(
            CustodyEventInbox inbox, CustodyEventQueue queue, TransactionRunner transactions, Duration lease,
            Clock clock) {
        this.inbox = inbox;
        this.queue = queue;
        this.transactions = transactions;
        this.lease = lease;
        this.clock = clock;
    }

    @Override
    public Class<DispatchCustodyEventsCommand> commandType() {
        return DispatchCustodyEventsCommand.class;
    }

    @Override
    public Integer handle(DispatchCustodyEventsCommand command) {
        Instant now = clock.instant();
        List<ReservedEvent> events =
                transactions.inTransaction(() -> inbox.reserveDue(now, now.plus(lease), BATCH_SIZE));
        events.forEach(queue::publish);
        return events.size();
    }
}
