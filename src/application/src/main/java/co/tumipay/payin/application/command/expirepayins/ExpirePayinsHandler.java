package co.tumipay.payin.application.command.expirepayins;

import co.tumipay.payin.application.shared.CommandHandler;
import co.tumipay.payin.application.shared.TransactionRunner;
import co.tumipay.payin.domain.payin.exception.ConcurrentPayinChangeException;
import co.tumipay.payin.domain.payin.model.PayinId;
import co.tumipay.payin.domain.payin.model.PayinOrder;
import co.tumipay.payin.domain.payin.port.PayinOrderRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/** Cada orden usa su propia transacción: un conflicto en una no deshace las demás. */
public final class ExpirePayinsHandler implements CommandHandler<ExpirePayinsCommand, List<PayinId>> {

    private static final int BATCH_SIZE = 100;

    private final PayinOrderRepository orders;
    private final TransactionRunner transactions;
    private final Duration grace;
    private final Clock clock;

    /** @param grace espera tras el vencimiento, para procesar antes los pagos hechos a tiempo y aún en camino */
    public ExpirePayinsHandler(
            PayinOrderRepository orders, TransactionRunner transactions, Duration grace, Clock clock) {
        this.orders = orders;
        this.transactions = transactions;
        this.grace = grace;
        this.clock = clock;
    }

    @Override
    public Class<ExpirePayinsCommand> commandType() {
        return ExpirePayinsCommand.class;
    }

    @Override
    public List<PayinId> handle(ExpirePayinsCommand command) {
        Instant cutoff = clock.instant().minus(grace);
        List<PayinId> overdue = transactions.inTransaction(() -> orders.findOverdue(cutoff, BATCH_SIZE));
        return overdue.stream().filter(this::expire).toList();
    }

    private boolean expire(PayinId id) {
        try {
            return transactions.inTransaction(() -> orders.findById(id).filter(this::expireNow).isPresent());
        } catch (ConcurrentPayinChangeException e) {
            // Ganó otro proceso, quizá un pago. El siguiente ciclo vuelve a evaluar la orden.
            return false;
        }
    }

    private boolean expireNow(PayinOrder order) {
        boolean expired = order.expireIfDue(clock.instant());
        if (expired) {
            orders.update(order);
        }
        return expired;
    }
}
