package co.tumipay.payin.application.command.createpayin;

import co.tumipay.payin.domain.payin.model.PayinId;

public record CreatePayinResult(PayinId payinId, boolean replayed) {
}
