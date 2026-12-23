package co.tumipay.payin.application.command.expirepayins;

import co.tumipay.payin.application.shared.Command;
import co.tumipay.payin.domain.payin.model.PayinId;
import java.util.List;

/** Cierra un lote de órdenes vencidas y devuelve las que cambiaron. Una lista vacía indica que no queda trabajo. */
public record ExpirePayinsCommand() implements Command<List<PayinId>> {
}
