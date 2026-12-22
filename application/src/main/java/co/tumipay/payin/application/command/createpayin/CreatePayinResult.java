package co.tumipay.payin.application.command.createpayin;

import co.tumipay.payin.domain.payin.PayinId;

public record CreatePayinResult(PayinId payinId, boolean replayed) {
}
