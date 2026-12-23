package co.tumipay.payin.application.command.custodyevent;

import co.tumipay.payin.application.shared.Command;
import co.tumipay.payin.domain.custody.model.CustodyEvent;

/** Responde true si el evento es nuevo y false si ya se había recibido. */
public record ReceiveCustodyEventCommand(CustodyEvent event, String rawPayload, String correlationId)
        implements Command<Boolean> {
}
