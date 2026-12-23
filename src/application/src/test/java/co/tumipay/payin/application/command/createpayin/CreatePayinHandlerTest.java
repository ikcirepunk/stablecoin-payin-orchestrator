package co.tumipay.payin.application.command.createpayin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.tumipay.payin.application.command.createpayin.exception.IdempotencyKeyReusedException;
import co.tumipay.payin.application.command.createpayin.model.ExpirationPolicy;
import co.tumipay.payin.application.command.createpayin.model.IdempotencyRecord;
import co.tumipay.payin.application.command.createpayin.port.IdempotencyStore;
import co.tumipay.payin.application.command.createpayin.service.DepositAddressAssigner;
import co.tumipay.payin.application.shared.TransactionRunner;
import co.tumipay.payin.domain.asset.enums.AddressFormat;
import co.tumipay.payin.domain.asset.exception.UnsupportedAssetNetworkException;
import co.tumipay.payin.domain.asset.model.AssetCode;
import co.tumipay.payin.domain.asset.model.AssetNetwork;
import co.tumipay.payin.domain.asset.model.AssetNetworkKey;
import co.tumipay.payin.domain.asset.model.BlockchainAddress;
import co.tumipay.payin.domain.asset.model.NetworkCode;
import co.tumipay.payin.domain.asset.port.AssetNetworkRepository;
import co.tumipay.payin.domain.custody.exception.CustodyRejectedException;
import co.tumipay.payin.domain.custody.exception.CustodyUnavailableException;
import co.tumipay.payin.domain.custody.model.DepositAddress;
import co.tumipay.payin.domain.custody.port.CustodyProvider;
import co.tumipay.payin.domain.merchant.model.MerchantId;
import co.tumipay.payin.domain.payin.enums.PayinStatus;
import co.tumipay.payin.domain.payin.enums.StatusReason;
import co.tumipay.payin.domain.payin.model.PayinId;
import co.tumipay.payin.domain.payin.model.PayinOrder;
import co.tumipay.payin.domain.payin.port.PayinOrderRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CreatePayinHandlerTest {

    private static final Instant NOW = Instant.parse("2026-01-10T10:00:00Z");
    private static final MerchantId MERCHANT = new MerchantId(UUID.randomUUID());
    private static final AssetNetworkKey USDC = new AssetNetworkKey(new AssetCode("USDC"), new NetworkCode("ETHEREUM"));
    private static final DepositAddress ADDRESS =
            new DepositAddress(AddressFormat.EVM.parse("address", "0x" + "a".repeat(40)), "simulated", "ref");

    @Spy
    private InMemoryOrders orders;
    @Mock
    private AssetNetworkRepository assetNetworks;
    @Mock
    private CustodyProvider custody;

    private final InMemoryIdempotency idempotency = new InMemoryIdempotency();
    private boolean insideTransaction;
    private CreatePayinHandler handler;

    @BeforeEach
    void setUp() {
        lenient().when(assetNetworks.findEnabled(USDC))
                .thenReturn(Optional.of(new AssetNetwork(USDC, "0xtoken", 6, 64, AddressFormat.EVM)));
        handler = handlerAt(NOW);
    }

    private CreatePayinHandler handlerAt(Instant instant) {
        Clock clock = Clock.fixed(instant, ZoneOffset.UTC);
        TransactionRunner transactions = new TransactionRunner() {
            @Override
            public <T> T inTransaction(Supplier<T> work) {
                insideTransaction = true;
                try {
                    return work.get();
                } finally {
                    insideTransaction = false;
                }
            }
        };
        return new CreatePayinHandler(
                orders, assetNetworks, idempotency, new DepositAddressAssigner(orders, custody, transactions, clock),
                transactions, new ExpirationPolicy(Duration.ofHours(1), Duration.ofDays(7)), clock);
    }

    private static CreatePayinCommand command(String amount, String network) {
        return new CreatePayinCommand(
                MERCHANT, "key-00000001", "ORDER-1", amount, "USDC", network, "CO", "https://merchant.example/hook",
                new CreatePayinCommand.PayerData("CC", "1000000001", "Ada Prueba", "ada@example.com", null),
                null, null, Map.of("cart", "77"));
    }

    private PayinOrder only() {
        return orders.stored.values().iterator().next();
    }

    @Test
    void storesTheOrderBeforeCallingCustodyAndOutsideAnyTransaction() {
        when(custody.createDepositAddress(any())).thenAnswer(call -> {
            assertThat(insideTransaction).isFalse();
            return ADDRESS;
        });

        CreatePayinResult result = handler.handle(command("1000000", "ETHEREUM"));

        InOrder sequence = inOrder(orders, custody);
        sequence.verify(orders).add(any());
        sequence.verify(custody).createDepositAddress(any());
        sequence.verify(orders).update(any());
        assertThat(result.replayed()).isFalse();
        assertThat(only().status()).isEqualTo(PayinStatus.AWAITING_PAYMENT);
        assertThat(only().details().requiredConfirmations()).isEqualTo(64);
        assertThat(only().details().expiresAt()).isEqualTo(NOW.plus(Duration.ofHours(1)));
    }

    @Test
    void aRepeatedRequestReturnsTheSameOrder() {
        when(custody.createDepositAddress(any())).thenReturn(ADDRESS);
        CreatePayinResult first = handler.handle(command("1000000", "ETHEREUM"));
        CreatePayinResult second = handler.handle(command("1000000", "ETHEREUM"));

        assertThat(second).isEqualTo(new CreatePayinResult(first.payinId(), true));
        verify(custody, times(1)).createDepositAddress(any());
    }

    @Test
    void rejectsAKeyReusedWithOtherContent() {
        when(custody.createDepositAddress(any())).thenReturn(ADDRESS);
        handler.handle(command("1000000", "ETHEREUM"));

        assertThatThrownBy(() -> handler.handle(command("2000000", "ETHEREUM")))
                .isInstanceOf(IdempotencyKeyReusedException.class);
        assertThat(orders.stored).hasSize(1);
    }

    @Test
    void aRetryCompletesAnOrderLeftWithoutAddress() {
        when(custody.createDepositAddress(any()))
                .thenThrow(new CustodyUnavailableException("timeout", null))
                .thenReturn(ADDRESS);

        handler.handle(command("1000000", "ETHEREUM"));
        assertThat(only().status()).isEqualTo(PayinStatus.CREATED);

        handler.handle(command("1000000", "ETHEREUM"));
        assertThat(only().status()).isEqualTo(PayinStatus.AWAITING_PAYMENT);
    }

    @Test
    void aRetryAfterTheDeadlineFailsTheOrder() {
        when(custody.createDepositAddress(any())).thenThrow(new CustodyUnavailableException("timeout", null));
        handler.handle(command("1000000", "ETHEREUM"));

        handlerAt(NOW.plus(Duration.ofHours(2))).handle(command("1000000", "ETHEREUM"));

        assertThat(only().status()).isEqualTo(PayinStatus.FAILED);
        assertThat(only().statusReason()).contains(StatusReason.DEPOSIT_ADDRESS_UNAVAILABLE);
        verify(custody, times(1)).createDepositAddress(any());
    }

    @Test
    void failsTheOrderWhenCustodyRejectsIt() {
        when(custody.createDepositAddress(any())).thenThrow(new CustodyRejectedException("unsupported"));
        handler.handle(command("1000000", "ETHEREUM"));
        assertThat(only().statusReason()).contains(StatusReason.CUSTODY_REJECTED);
    }

    @Test
    void rejectsAnAssetNotAvailableOnTheNetwork() {
        assertThatThrownBy(() -> handler.handle(command("1000000", "STELLAR")))
                .isInstanceOf(UnsupportedAssetNetworkException.class)
                .hasMessage("Asset USDC is not available on network STELLAR");
        verify(orders, never()).add(any());
        assertThat(idempotency.records).isEmpty();
    }

    static class InMemoryOrders implements PayinOrderRepository {
        final Map<PayinId, PayinOrder> stored = new HashMap<>();

        @Override
        public void add(PayinOrder order) {
            stored.put(order.id(), order);
        }

        @Override
        public void update(PayinOrder order) {
            stored.put(order.id(), order);
        }

        @Override
        public Optional<PayinOrder> findById(PayinId id) {
            return Optional.ofNullable(stored.get(id));
        }

        @Override
        public Optional<PayinOrder> findByDepositAddress(NetworkCode network, BlockchainAddress address) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<PayinId> findOverdue(Instant cutoff, int limit) {
            throw new UnsupportedOperationException();
        }
    }

    static class InMemoryIdempotency implements IdempotencyStore {
        final Map<String, IdempotencyRecord> records = new HashMap<>();

        @Override
        public boolean tryReserve(IdempotencyRecord entry) {
            return records.putIfAbsent(entry.key(), entry) == null;
        }

        @Override
        public Optional<IdempotencyRecord> find(MerchantId merchantId, String key) {
            return Optional.ofNullable(records.get(key));
        }
    }
}
