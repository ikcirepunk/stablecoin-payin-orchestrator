package co.tumipay.payin.application.query.getpayin;

import co.tumipay.payin.application.shared.QueryHandler;
import co.tumipay.payin.domain.shared.DomainException;
import co.tumipay.payin.domain.shared.ErrorCode;

public final class GetPayinHandler implements QueryHandler<GetPayinQuery, PayinView> {

    private final PayinReadRepository payins;

    public GetPayinHandler(PayinReadRepository payins) {
        this.payins = payins;
    }

    @Override
    public Class<GetPayinQuery> queryType() {
        return GetPayinQuery.class;
    }

    @Override
    public PayinView handle(GetPayinQuery query) {
        return payins.find(query.merchantId(), query.payinId())
                .orElseThrow(() -> new DomainException(ErrorCode.PAYIN_NOT_FOUND, "Pay-in not found"));
    }
}
