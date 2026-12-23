package co.tumipay.payin.domain.onchain;

import co.tumipay.payin.domain.shared.DomainException;
import co.tumipay.payin.domain.shared.ErrorCode;

public final class NetworkNotReadableException extends DomainException {

    public NetworkNotReadableException() {
        super(ErrorCode.NETWORK_NOT_READABLE, "Network has no on-chain reader");
    }
}
