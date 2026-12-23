package co.tumipay.payin.infrastructure.demo;

import co.tumipay.payin.application.query.getbalance.BalanceView;
import java.time.Instant;
import java.util.List;

/** El saldo del comercio de demostración y los últimos cambios de sus órdenes, del más reciente al más antiguo. */
record DemoSnapshot(BalanceView balance, List<Movement> movements) {

    /** @param amount el pagado si ya hay una transferencia; si no, el esperado */
    record Movement(
            long id, String merchantOrderId, String status, String reason, String amount, int decimals,
            Instant occurredAt) {
    }
}
