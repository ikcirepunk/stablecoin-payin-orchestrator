package co.tumipay.payin.application.command.createpayin.service;

import co.tumipay.payin.application.shared.TransactionRunner;
import co.tumipay.payin.domain.custody.exception.CustodyRejectedException;
import co.tumipay.payin.domain.custody.exception.CustodyUnavailableException;
import co.tumipay.payin.domain.custody.model.DepositAddress;
import co.tumipay.payin.domain.custody.model.DepositAddressRequest;
import co.tumipay.payin.domain.custody.port.CustodyProvider;
import co.tumipay.payin.domain.payin.enums.PayinStatus;
import co.tumipay.payin.domain.payin.enums.StatusReason;
import co.tumipay.payin.domain.payin.exception.ConcurrentPayinChangeException;
import co.tumipay.payin.domain.payin.exception.PayinNotFoundException;
import co.tumipay.payin.domain.payin.model.PayinId;
import co.tumipay.payin.domain.payin.model.PayinOrder;
import co.tumipay.payin.domain.payin.port.PayinOrderRepository;
import java.time.Clock;
import java.util.function.Consumer;

/** Completa una orden en CREATED. Se puede repetir sin efectos adicionales. */
public final class DepositAddressAssigner {

    private final PayinOrderRepository orders;
    private final CustodyProvider custody;
    private final TransactionRunner transactions;
    private final Clock clock;

    public DepositAddressAssigner(
            PayinOrderRepository orders, CustodyProvider custody, TransactionRunner transactions, Clock clock) {
        this.orders = orders;
        this.custody = custody;
        this.transactions = transactions;
        this.clock = clock;
    }

    public void assignIfMissing(PayinId payinId) {
        PayinOrder order = transactions.inTransaction(() -> load(payinId));
        if (order.status() != PayinStatus.CREATED) {
            return;
        }
        if (!clock.instant().isBefore(order.details().expiresAt())) {
            changeIfStillCreated(payinId, current -> current.expireIfDue(clock.instant()));
            return;
        }
        try {
            // Fuera de transacción: el proveedor puede tardar y no debe retener una conexión.
            DepositAddress address = custody.createDepositAddress(
                    new DepositAddressRequest(payinId, order.details().assetNetwork()));
            changeIfStillCreated(payinId, current -> current.assignDepositAddress(address, clock.instant()));
        } catch (CustodyRejectedException e) {
            changeIfStillCreated(payinId, current -> current.fail(StatusReason.CUSTODY_REJECTED, clock.instant()));
        } catch (CustodyUnavailableException e) {
            // La orden sigue en CREATED y un reintento la completa.
        }
    }

    private void changeIfStillCreated(PayinId payinId, Consumer<PayinOrder> change) {
        try {
            transactions.inTransaction(() -> {
                PayinOrder order = load(payinId);
                if (order.status() == PayinStatus.CREATED) {
                    change.accept(order);
                    orders.update(order);
                }
                return null;
            });
        } catch (ConcurrentPayinChangeException e) {
            // Otro proceso completó la misma orden primero; su resultado es equivalente.
        }
    }

    private PayinOrder load(PayinId payinId) {
        return orders.findById(payinId)
                .orElseThrow(PayinNotFoundException::new);
    }
}
