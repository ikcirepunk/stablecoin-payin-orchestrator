package co.tumipay.payin.application.command.notifymerchant;

import co.tumipay.payin.application.shared.Command;
import java.util.Optional;

/** Intenta entregar la siguiente notificación pendiente. Vacío si no hay ninguna. */
public record DeliverNotificationCommand() implements Command<Optional<DeliveryAttempt>> {
}
