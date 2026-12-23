package co.tumipay.payin.domain.payin.model;

import co.tumipay.payin.domain.shared.Check;
import java.util.UUID;

public record PayinId(UUID value) {

    public PayinId {
        Check.required("payin_id", value);
    }

    public static PayinId random() {
        return new PayinId(UUID.randomUUID());
    }
}
