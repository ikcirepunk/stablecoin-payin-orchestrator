package co.tumipay.payin.domain.onchain;

import co.tumipay.payin.domain.shared.DomainException;
import co.tumipay.payin.domain.shared.ErrorCode;

public final class OnChainTransactionNotFoundException extends DomainException {

    public OnChainTransactionNotFoundException() {
        super(ErrorCode.ONCHAIN_TRANSACTION_NOT_FOUND, "Transaction not found or not yet in a block");
    }
}
