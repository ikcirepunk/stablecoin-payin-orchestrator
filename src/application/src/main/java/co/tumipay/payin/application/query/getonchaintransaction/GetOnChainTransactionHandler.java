package co.tumipay.payin.application.query.getonchaintransaction;

import co.tumipay.payin.application.shared.QueryHandler;
import co.tumipay.payin.domain.shared.DomainException;
import co.tumipay.payin.domain.shared.ErrorCode;

public final class GetOnChainTransactionHandler
        implements QueryHandler<GetOnChainTransactionQuery, OnChainTransactionView> {

    private final OnChainReader reader;

    public GetOnChainTransactionHandler(OnChainReader reader) {
        this.reader = reader;
    }

    @Override
    public Class<GetOnChainTransactionQuery> queryType() {
        return GetOnChainTransactionQuery.class;
    }

    @Override
    public OnChainTransactionView handle(GetOnChainTransactionQuery query) {
        if (!reader.canRead(query.network())) {
            throw new DomainException(ErrorCode.NETWORK_NOT_READABLE, "Network has no on-chain reader");
        }
        return reader.find(query.network(), query.txHash()).orElseThrow(() -> new DomainException(
                ErrorCode.ONCHAIN_TRANSACTION_NOT_FOUND, "Transaction not found or not yet in a block"));
    }
}
