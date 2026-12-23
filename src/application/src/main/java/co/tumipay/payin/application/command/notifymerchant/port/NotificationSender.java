package co.tumipay.payin.application.command.notifymerchant.port;

import co.tumipay.payin.application.command.notifymerchant.model.PendingNotification;
import java.util.Optional;

public interface NotificationSender {

    /** @return el motivo del fallo, o vacío si el comercio confirmó la recepción */
    Optional<String> send(PendingNotification notification);
}
