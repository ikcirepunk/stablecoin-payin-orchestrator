package co.tumipay.payin.domain.ledger;

import co.tumipay.payin.domain.asset.AssetAmount;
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
