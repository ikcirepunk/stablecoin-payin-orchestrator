package co.tumipay.payin.application.command.custodyevent;

import co.tumipay.payin.application.shared.Command;
import java.util.Optional;
import java.util.UUID;

/** Responde vacío si el evento ya se procesó o lo tiene otro proceso. */
public record ProcessCustodyEventCommand(UUID eventId) implements Command<Optional<ProcessedCustodyEvent>> {
}
