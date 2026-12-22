package co.tumipay.payin.application.command.notifymerchant;

import java.util.Optional;

public interface NotificationSender {

    /** @return el motivo del fallo, o vacío si el comercio confirmó la recepción */
    Optional<String> send(PendingNotification notification);
}
