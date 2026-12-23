package co.tumipay.payin.domain.ledger;

import co.tumipay.payin.domain.shared.DomainException;
import co.tumipay.payin.domain.shared.ErrorCode;

public final class UnbalancedEntryException extends DomainException {

    public UnbalancedEntryException() {
        super(ErrorCode.UNBALANCED_ENTRY, "An entry needs at least two postings of one asset and network with equal debits and credits");
    }
}
