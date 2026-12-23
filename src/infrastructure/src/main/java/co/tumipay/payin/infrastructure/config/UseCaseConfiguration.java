package co.tumipay.payin.infrastructure.config;

import co.tumipay.payin.application.command.createpayin.CreatePayinHandler;
import co.tumipay.payin.application.command.createpayin.model.ExpirationPolicy;
import co.tumipay.payin.application.command.createpayin.port.IdempotencyStore;
import co.tumipay.payin.application.command.createpayin.service.DepositAddressAssigner;
import co.tumipay.payin.application.command.custodyevent.DispatchCustodyEventsHandler;
import co.tumipay.payin.application.command.custodyevent.ProcessCustodyEventHandler;
import co.tumipay.payin.application.command.custodyevent.ReceiveCustodyEventHandler;
import co.tumipay.payin.application.command.custodyevent.port.CustodyEventInbox;
import co.tumipay.payin.application.command.custodyevent.port.CustodyEventQueue;
import co.tumipay.payin.application.command.expirepayins.ExpirePayinsHandler;
import co.tumipay.payin.application.command.notifymerchant.DeliverNotificationHandler;
import co.tumipay.payin.application.command.notifymerchant.port.NotificationOutbox;
import co.tumipay.payin.application.command.notifymerchant.port.NotificationSender;
import co.tumipay.payin.application.query.getbalance.GetBalanceHandler;
import co.tumipay.payin.application.query.getbalance.port.BalanceReadRepository;
import co.tumipay.payin.application.query.getonchaintransaction.GetOnChainTransactionHandler;
import co.tumipay.payin.application.query.getonchaintransaction.port.OnChainReader;
import co.tumipay.payin.application.query.getpayin.GetPayinHandler;
import co.tumipay.payin.application.query.getpayin.port.PayinReadRepository;
import co.tumipay.payin.application.shared.TransactionRunner;
import co.tumipay.payin.domain.asset.port.AssetNetworkRepository;
import co.tumipay.payin.domain.custody.port.CustodyProvider;
import co.tumipay.payin.domain.ledger.port.LedgerRepository;
import co.tumipay.payin.domain.payin.port.PayinOrderRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Raíz de composición: el único lugar que conecta los casos de uso con sus adaptadores. */
@Configuration(proxyBeanMethods = false)
class UseCaseConfiguration {

    /** PostgreSQL guarda microsegundos; con la misma precisión, lo escrito es igual a lo leído. */
    @Bean
    Clock clock() {
        return Clock.tick(Clock.systemUTC(), Duration.of(1, ChronoUnit.MICROS));
    }

    @Bean
    DepositAddressAssigner depositAddressAssigner(
            PayinOrderRepository orders, CustodyProvider custody, TransactionRunner transactions, Clock clock) {
        return new DepositAddressAssigner(orders, custody, transactions, clock);
    }

    @Bean
    CreatePayinHandler createPayinHandler(
            PayinOrderRepository orders, AssetNetworkRepository assetNetworks, IdempotencyStore idempotency,
            DepositAddressAssigner depositAddresses, TransactionRunner transactions,
            PayinProperties properties, Clock clock) {
        ExpirationPolicy expiration = new ExpirationPolicy(
                properties.expiration().defaultDuration(), properties.expiration().maxDuration());
        return new CreatePayinHandler(
                orders, assetNetworks, idempotency, depositAddresses, transactions, expiration, clock);
    }

    @Bean
    ReceiveCustodyEventHandler receiveCustodyEventHandler(CustodyEventInbox inbox, Clock clock) {
        return new ReceiveCustodyEventHandler(inbox, clock);
    }

    @Bean
    DispatchCustodyEventsHandler dispatchCustodyEventsHandler(
            CustodyEventInbox inbox, CustodyEventQueue queue, TransactionRunner transactions,
            PayinProperties properties, Clock clock) {
        return new DispatchCustodyEventsHandler(inbox, queue, transactions, properties.eventLease(), clock);
    }

    @Bean
    ProcessCustodyEventHandler processCustodyEventHandler(
            CustodyEventInbox inbox, PayinOrderRepository orders, AssetNetworkRepository assetNetworks,
            LedgerRepository ledger, TransactionRunner transactions, PayinProperties properties, Clock clock) {
        return new ProcessCustodyEventHandler(
                inbox, orders, assetNetworks, ledger, transactions, properties.eventRetry().toPolicy(), clock);
    }

    @Bean
    ExpirePayinsHandler expirePayinsHandler(
            PayinOrderRepository orders, TransactionRunner transactions, PayinProperties properties, Clock clock) {
        return new ExpirePayinsHandler(orders, transactions, properties.expiration().grace(), clock);
    }

    @Bean
    DeliverNotificationHandler deliverNotificationHandler(
            NotificationOutbox outbox, NotificationSender sender, TransactionRunner transactions,
            PayinProperties properties, Clock clock) {
        return new DeliverNotificationHandler(
                outbox, sender, transactions, properties.notificationRetry().toPolicy(),
                properties.notificationLease(), clock);
    }

    @Bean
    GetBalanceHandler getBalanceHandler(BalanceReadRepository balances) {
        return new GetBalanceHandler(balances);
    }

    @Bean
    GetOnChainTransactionHandler getOnChainTransactionHandler(OnChainReader reader) {
        return new GetOnChainTransactionHandler(reader);
    }

    @Bean
    GetPayinHandler getPayinHandler(PayinReadRepository payins) {
        return new GetPayinHandler(payins);
    }
}
