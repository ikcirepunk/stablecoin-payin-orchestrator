package co.tumipay.payin.application.query.getonchaintransaction;

import co.tumipay.payin.application.query.getonchaintransaction.port.OnChainReader;
import co.tumipay.payin.application.shared.QueryHandler;
import co.tumipay.payin.domain.onchain.exception.NetworkNotReadableException;
import co.tumipay.payin.domain.onchain.exception.OnChainTransactionNotFoundException;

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
            throw new NetworkNotReadableException();
        }
        return reader.find(query.network(), query.txHash()).orElseThrow(OnChainTransactionNotFoundException::new);
    }
}
