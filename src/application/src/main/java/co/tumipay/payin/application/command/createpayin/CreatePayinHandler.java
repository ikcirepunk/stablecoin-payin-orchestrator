package co.tumipay.payin.application.command.createpayin;

import co.tumipay.payin.application.shared.CommandHandler;
import co.tumipay.payin.application.shared.TransactionRunner;
import co.tumipay.payin.domain.asset.AssetAmount;
import co.tumipay.payin.domain.asset.AssetCode;
import co.tumipay.payin.domain.asset.AssetNetwork;
import co.tumipay.payin.domain.asset.AssetNetworkKey;
import co.tumipay.payin.domain.asset.AssetNetworkRepository;
import co.tumipay.payin.domain.asset.BlockchainAddress;
import co.tumipay.payin.domain.asset.NetworkCode;
import co.tumipay.payin.domain.payin.CountryCode;
import co.tumipay.payin.domain.payin.Payer;
import co.tumipay.payin.domain.payin.PayinDetails;
import co.tumipay.payin.domain.payin.PayinId;
import co.tumipay.payin.domain.payin.PayinOrder;
import co.tumipay.payin.domain.payin.PayinOrderRepository;
import co.tumipay.payin.domain.payin.WebhookUrl;
import co.tumipay.payin.domain.shared.DomainException;
import co.tumipay.payin.domain.shared.ErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

public final class CreatePayinHandler implements CommandHandler<CreatePayinCommand, CreatePayinResult> {

    private final PayinOrderRepository orders;
    private final AssetNetworkRepository assetNetworks;
    private final IdempotencyStore idempotency;
    private final DepositAddressAssigner depositAddresses;
    private final TransactionRunner transactions;
    private final ExpirationPolicy expiration;
    private final Clock clock;

    public CreatePayinHandler(
            PayinOrderRepository orders, AssetNetworkRepository assetNetworks, IdempotencyStore idempotency,
            DepositAddressAssigner depositAddresses, TransactionRunner transactions,
            ExpirationPolicy expiration, Clock clock) {
        this.orders = orders;
        this.assetNetworks = assetNetworks;
        this.idempotency = idempotency;
        this.depositAddresses = depositAddresses;
        this.transactions = transactions;
        this.expiration = expiration;
        this.clock = clock;
    }

    @Override
    public Class<CreatePayinCommand> commandType() {
        return CreatePayinCommand.class;
    }

    @Override
    public CreatePayinResult handle(CreatePayinCommand command) {
        String fingerprint = RequestFingerprint.of(command);
        CreatePayinResult result = findPrevious(command, fingerprint)
                .or(() -> register(command, fingerprint))
                .or(() -> findPrevious(command, fingerprint))
                .orElseThrow(() -> new IllegalStateException("The idempotency key is reserved but has no order"));
        depositAddresses.assignIfMissing(result.payinId());
        return result;
    }

    private Optional<CreatePayinResult> findPrevious(CreatePayinCommand command, String fingerprint) {
        return idempotency.find(command.merchantId(), command.idempotencyKey()).map(previous -> {
            if (!previous.fingerprint().equals(fingerprint)) {
                throw new DomainException(
                        ErrorCode.IDEMPOTENCY_KEY_REUSED, "Idempotency-Key was already used with different content");
            }
            return new CreatePayinResult(previous.payinId(), true);
        });
    }

    /** @return vacío si otra petición simultánea reservó la clave primero */
    private Optional<CreatePayinResult> register(CreatePayinCommand command, String fingerprint) {
        PayinOrder order = newOrder(command);
        IdempotencyRecord reservation = new IdempotencyRecord(
                command.merchantId(), command.idempotencyKey(), fingerprint, order.id(), order.details().createdAt());
        boolean registered = transactions.inTransaction(() -> {
            // Se reserva antes de guardar la orden: así una petición simultánea idéntica espera aquí
            // y se reconoce como repetición, no como orden duplicada.
            if (!idempotency.tryReserve(reservation)) {
                return false;
            }
            orders.add(order);
            return true;
        });
        return registered ? Optional.of(new CreatePayinResult(order.id(), false)) : Optional.empty();
    }

    private PayinOrder newOrder(CreatePayinCommand command) {
        AssetAmount amount = AssetAmount.parse("expected_amount", command.expectedAmount());
        AssetNetwork assetNetwork = findAssetNetwork(command);
        Instant now = clock.instant();
        return PayinOrder.create(new PayinDetails(
                PayinId.random(), command.merchantId(), command.merchantOrderId(), assetNetwork.key(), amount,
                assetNetwork.requiredConfirmations(), new CountryCode(command.country()),
                new WebhookUrl(command.webhookUrl()), payer(command.payer(), assetNetwork), command.description(),
                command.metadata(), now, expiration.expirationFor(now, command.expiresInMinutes())));
    }

    private AssetNetwork findAssetNetwork(CreatePayinCommand command) {
        AssetNetworkKey key = new AssetNetworkKey(new AssetCode(command.asset()), new NetworkCode(command.network()));
        return assetNetworks.findEnabled(key).orElseThrow(() -> new DomainException(
                ErrorCode.UNSUPPORTED_ASSET_NETWORK,
                "Asset " + command.asset() + " is not available on network " + command.network()));
    }

    private static Payer payer(CreatePayinCommand.PayerData data, AssetNetwork assetNetwork) {
        BlockchainAddress wallet = data.walletAddress() == null
                ? null
                : assetNetwork.addressFormat().parse("payer.wallet_address", data.walletAddress());
        return new Payer(data.documentType(), data.documentNumber(), data.fullName(), data.email(), wallet);
    }
}
