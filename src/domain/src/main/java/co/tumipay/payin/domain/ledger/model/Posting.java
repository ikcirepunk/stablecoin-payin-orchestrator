package co.tumipay.payin.domain.ledger.model;

import co.tumipay.payin.domain.asset.model.AssetAmount;
import co.tumipay.payin.domain.ledger.enums.Direction;
import co.tumipay.payin.domain.shared.Check;

public record Posting(LedgerAccount account, Direction direction, AssetAmount amount) {

    public Posting {
        Check.required("account", account);
        Check.required("direction", direction);
        Check.required("amount", amount);
    }

    Posting inverted() {
        return new Posting(account, direction.opposite(), amount);
    }
}
