package co.tumipay.payin.domain.onchain.exception;

import co.tumipay.payin.domain.shared.enums.ErrorCode;
import co.tumipay.payin.domain.shared.exception.DomainException;

public final class NetworkNotReadableException extends DomainException {

    public NetworkNotReadableException() {
        super(ErrorCode.NETWORK_NOT_READABLE, "Network has no on-chain reader");
    }
}
