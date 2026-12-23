package co.tumipay.payin.infrastructure.adapter.out.persistence.entity;

import co.tumipay.payin.domain.payin.PayinStatus;
import co.tumipay.payin.domain.payin.StatusChange;
import co.tumipay.payin.domain.payin.StatusReason;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "payin_status_history")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StatusHistoryEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private UUID payinId;

    @Enumerated(EnumType.STRING)
    private PayinStatus fromStatus;

    @Enumerated(EnumType.STRING)
    private PayinStatus toStatus;

    @Enumerated(EnumType.STRING)
    private StatusReason reason;

    private UUID onchainTransactionId;
    private Instant occurredAt;

    public StatusHistoryEntity(UUID payinId, StatusChange change, UUID onchainTransactionId) {
        this.payinId = payinId;
        this.fromStatus = change.from();
        this.toStatus = change.to();
        this.reason = change.reason();
        this.onchainTransactionId = onchainTransactionId;
        this.occurredAt = change.occurredAt();
    }
}
