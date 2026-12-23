package co.tumipay.payin.application.command.notifymerchant;

import co.tumipay.payin.domain.payin.model.PayinId;
import java.util.UUID;

/** Resultado de un intento, para los logs. {@code error} es nulo si se entregó. */
public record DeliveryAttempt(UUID notificationId, PayinId payinId, int attempt, Outcome outcome, String error) {

    public enum Outcome { DELIVERED, RETRY_SCHEDULED, FAILED }
}
