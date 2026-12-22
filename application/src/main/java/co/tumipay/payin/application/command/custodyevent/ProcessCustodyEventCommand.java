package co.tumipay.payin.application.command.custodyevent;

import co.tumipay.payin.application.shared.Command;
import java.util.Optional;

/** Procesa el siguiente evento pendiente. Responde vacío si no hay ninguno. */
public record ProcessCustodyEventCommand() implements Command<Optional<ProcessedCustodyEvent>> {
}
