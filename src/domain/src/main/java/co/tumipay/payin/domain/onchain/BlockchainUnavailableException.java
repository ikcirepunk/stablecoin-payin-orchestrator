package co.tumipay.payin.domain.onchain;

import co.tumipay.payin.domain.shared.DomainException;
import co.tumipay.payin.domain.shared.ErrorCode;

public final class BlockchainUnavailableException extends DomainException {

    public BlockchainUnavailableException() {
        super(ErrorCode.BLOCKCHAIN_UNAVAILABLE, "Blockchain node is not available");
    }
}
