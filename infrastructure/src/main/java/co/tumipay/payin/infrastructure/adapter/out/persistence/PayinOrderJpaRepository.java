package co.tumipay.payin.infrastructure.adapter.out.persistence;

import co.tumipay.payin.infrastructure.adapter.out.persistence.entity.PayinOrderEntity;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface PayinOrderJpaRepository extends JpaRepository<PayinOrderEntity, UUID> {
}
