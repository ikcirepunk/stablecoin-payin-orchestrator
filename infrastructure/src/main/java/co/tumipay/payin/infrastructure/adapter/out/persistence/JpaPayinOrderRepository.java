package co.tumipay.payin.infrastructure.adapter.out.persistence;

import co.tumipay.payin.domain.asset.BlockchainAddress;
import co.tumipay.payin.domain.asset.NetworkCode;
import co.tumipay.payin.domain.merchant.MerchantId;
import co.tumipay.payin.domain.payin.Payer;
import co.tumipay.payin.domain.payin.PayinId;
import co.tumipay.payin.domain.payin.PayinOrder;
import co.tumipay.payin.domain.payin.PayinOrderRepository;
import co.tumipay.payin.domain.payin.StatusChange;
import co.tumipay.payin.domain.shared.DomainException;
import co.tumipay.payin.domain.shared.ErrorCode;
import co.tumipay.payin.infrastructure.adapter.out.persistence.entity.AssetNetworkEntity;
import co.tumipay.payin.infrastructure.adapter.out.persistence.entity.OnchainTransactionEntity;
import co.tumipay.payin.infrastructure.adapter.out.persistence.entity.PayerEntity;
import co.tumipay.payin.infrastructure.adapter.out.persistence.entity.PayinOrderEntity;
import co.tumipay.payin.infrastructure.adapter.out.persistence.entity.StatusHistoryEntity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.OptimisticLockException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Exige una transacción abierta: el caso de uso decide sus límites. */
@Repository
@Transactional(propagation = Propagation.MANDATORY)
class JpaPayinOrderRepository implements PayinOrderRepository {

    private static final String MERCHANT_ORDER_CONSTRAINT = "uq_payin_orders_merchant_order";

    private final PayinOrderJpaRepository orders;
    private final AssetNetworkJpaRepository assetNetworks;
    private final EntityManager entityManager;
    private final JdbcClient jdbc;
    private final StatusNotificationWriter notifications;

    JpaPayinOrderRepository(
            PayinOrderJpaRepository orders, AssetNetworkJpaRepository assetNetworks,
            EntityManager entityManager, JdbcClient jdbc, StatusNotificationWriter notifications) {
        this.orders = orders;
        this.assetNetworks = assetNetworks;
        this.entityManager = entityManager;
        this.jdbc = jdbc;
        this.notifications = notifications;
    }

    @Override
    public void add(PayinOrder order) {
        UUID payerId = upsertPayer(order.details().merchantId(), order.details().payer());
        PayerEntity payer = entityManager.getReference(PayerEntity.class, payerId);
        try {
            PayinOrderEntity entity = orders.saveAndFlush(new PayinOrderEntity(order, payer, assetNetworkOf(order)));
            appendHistory(order, entity);
        } catch (DataIntegrityViolationException e) {
            if (violates(e, MERCHANT_ORDER_CONSTRAINT)) {
                throw new DomainException(ErrorCode.DUPLICATE_MERCHANT_ORDER, "Merchant order id already used");
            }
            throw e;
        }
    }

    @Override
    public void update(PayinOrder order) {
        PayinOrderEntity entity = orders.findById(order.id().value())
                .orElseThrow(() -> new DomainException(ErrorCode.PAYIN_NOT_FOUND, "Pay-in not found"));
        if (entity.getVersion() != order.version()) {
            throw concurrentModification();
        }
        try {
            // Incrementa la versión aunque solo cambie una transferencia: todo el agregado comparte versión.
            entityManager.lock(entity, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
            entity.update(order);
            entityManager.flush();
            appendHistory(order, entity);
        } catch (OptimisticLockException e) {
            throw concurrentModification();
        }
    }

    @Override
    public Optional<PayinOrder> findById(PayinId id) {
        return orders.findById(id.value()).map(PayinOrderMapper::toDomain);
    }

    @Override
    public Optional<PayinOrder> findByDepositAddress(NetworkCode network, BlockchainAddress address) {
        return orders.findByDepositAddress_NetworkCodeAndDepositAddress_Address(network.value(), address.value())
                .map(PayinOrderMapper::toDomain);
    }

    @Override
    public List<PayinId> findOverdue(Instant cutoff, int limit) {
        return jdbc.sql("""
                        SELECT id FROM payin_orders
                         WHERE status IN ('CREATED', 'AWAITING_PAYMENT') AND expires_at <= :cutoff
                         ORDER BY expires_at LIMIT :limit
                        """)
                .param("cutoff", cutoff.atOffset(ZoneOffset.UTC))
                .param("limit", limit)
                .query((row, index) -> new PayinId(row.getObject("id", UUID.class)))
                .list();
    }

    private void appendHistory(PayinOrder order, PayinOrderEntity entity) {
        for (StatusChange change : order.pullStatusChanges()) {
            UUID transactionId = change.transfer() == null
                    ? null
                    : entity.findTransaction(change.transfer()).map(OnchainTransactionEntity::getId).orElseThrow();
            entityManager.persist(new StatusHistoryEntity(entity.getId(), change, transactionId));
            // La creación no se avisa: el comercio ya la recibió en la respuesta.
            if (change.from() != null) {
                notifications.write(order, change);
            }
        }
    }

    private AssetNetworkEntity assetNetworkOf(PayinOrder order) {
        String asset = order.details().assetNetwork().asset().value();
        String network = order.details().assetNetwork().network().value();
        return assetNetworks.findByAssetCodeAndNetworkCode(asset, network).orElseThrow();
    }

    private UUID upsertPayer(MerchantId merchantId, Payer payer) {
        return jdbc.sql("""
                        INSERT INTO payers (id, merchant_id, document_type, document_number, full_name, email)
                        VALUES (:id, :merchant, :type, :number, :name, :email)
                        ON CONFLICT (merchant_id, document_type, document_number)
                        DO UPDATE SET full_name = excluded.full_name, email = excluded.email, updated_at = now()
                        RETURNING id
                        """)
                .param("id", UUID.randomUUID())
                .param("merchant", merchantId.value())
                .param("type", payer.documentType())
                .param("number", payer.documentNumber())
                .param("name", payer.fullName())
                .param("email", payer.email())
                .query(UUID.class)
                .single();
    }

    private static boolean violates(DataIntegrityViolationException e, String constraint) {
        return e.getCause() instanceof ConstraintViolationException cause
                && constraint.equalsIgnoreCase(cause.getConstraintName());
    }

    private static DomainException concurrentModification() {
        return new DomainException(ErrorCode.CONCURRENT_MODIFICATION, "The pay-in was modified by another operation");
    }
}
