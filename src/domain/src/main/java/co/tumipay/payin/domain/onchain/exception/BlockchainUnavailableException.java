package co.tumipay.payin.domain.onchain.exception;

import co.tumipay.payin.domain.shared.enums.ErrorCode;
import co.tumipay.payin.domain.shared.exception.DomainException;

public final class BlockchainUnavailableException extends DomainException {

    public BlockchainUnavailableException() {
        super(ErrorCode.BLOCKCHAIN_UNAVAILABLE, "Blockchain node is not available");
    }
}
