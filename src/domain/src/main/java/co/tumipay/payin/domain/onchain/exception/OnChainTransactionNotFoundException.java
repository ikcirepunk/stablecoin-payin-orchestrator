package co.tumipay.payin.domain.onchain.exception;

import co.tumipay.payin.domain.shared.enums.ErrorCode;
import co.tumipay.payin.domain.shared.exception.DomainException;

public final class OnChainTransactionNotFoundException extends DomainException {

    public OnChainTransactionNotFoundException() {
        super(ErrorCode.ONCHAIN_TRANSACTION_NOT_FOUND, "Transaction not found or not yet in a block");
    }
}
