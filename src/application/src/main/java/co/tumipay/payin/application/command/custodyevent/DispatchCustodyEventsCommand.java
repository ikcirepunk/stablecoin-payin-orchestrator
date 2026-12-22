package co.tumipay.payin.application.command.custodyevent;

import co.tumipay.payin.application.shared.Command;

/** Publica en la cola un lote de eventos pendientes. Responde cuántos; cero si no había ninguno. */
public record DispatchCustodyEventsCommand() implements Command<Integer> {
}
