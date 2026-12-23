package co.tumipay.payin.domain.ledger.exception;

import co.tumipay.payin.domain.shared.enums.ErrorCode;
import co.tumipay.payin.domain.shared.exception.DomainException;

public final class UnbalancedEntryException extends DomainException {

    public UnbalancedEntryException() {
        super(ErrorCode.UNBALANCED_ENTRY, "An entry needs at least two postings of one asset and network with equal debits and credits");
    }
}
