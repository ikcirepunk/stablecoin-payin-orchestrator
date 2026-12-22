package co.tumipay.payin.infrastructure.adapter.in.web;

import co.tumipay.payin.application.query.getbalance.BalanceView;
import co.tumipay.payin.application.query.getbalance.GetBalanceQuery;
import co.tumipay.payin.application.shared.QueryBus;
import co.tumipay.payin.domain.asset.AssetCode;
import co.tumipay.payin.domain.merchant.MerchantId;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
class BalanceController {

    private final QueryBus queries;

    BalanceController(QueryBus queries) {
        this.queries = queries;
    }

    @GetMapping("/v1/balances/{asset}")
    ApiResponse<BalanceView> get(MerchantId merchantId, @PathVariable String asset) {
        return ApiResponse.success(queries.ask(new GetBalanceQuery(merchantId, new AssetCode(asset))));
    }
}
