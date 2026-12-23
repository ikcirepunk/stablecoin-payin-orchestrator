package co.tumipay.payin.domain.payin.enums;

import java.util.Set;

public enum PayinStatus {
    CREATED,
    AWAITING_PAYMENT,
    DETECTED,
    CONFIRMED,
    SETTLED,
    EXPIRED,
    ON_HOLD,
    FAILED;

    public Set<PayinStatus> allowedTargets() {
        return switch (this) {
            case CREATED -> Set.of(AWAITING_PAYMENT, FAILED);
            case AWAITING_PAYMENT -> Set.of(DETECTED, EXPIRED, ON_HOLD, FAILED);
            case DETECTED -> Set.of(CONFIRMED, AWAITING_PAYMENT, ON_HOLD, FAILED);
            case CONFIRMED -> Set.of(SETTLED, AWAITING_PAYMENT, ON_HOLD, FAILED);
            case SETTLED, EXPIRED -> Set.of(ON_HOLD);
            case ON_HOLD -> Set.of(AWAITING_PAYMENT);
            case FAILED -> Set.of();
        };
    }

    public boolean canMoveTo(PayinStatus target) {
        return allowedTargets().contains(target);
    }
}
