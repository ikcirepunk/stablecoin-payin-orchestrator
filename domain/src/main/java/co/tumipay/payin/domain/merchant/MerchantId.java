package co.tumipay.payin.domain.merchant;

import co.tumipay.payin.domain.shared.Check;
import java.util.UUID;

public record MerchantId(UUID value) {

    public MerchantId {
        Check.required("merchant_id", value);
    }
}
