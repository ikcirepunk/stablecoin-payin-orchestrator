package co.tumipay.payin.application.query.getbalance;

import co.tumipay.payin.application.query.getbalance.BalanceView.NetworkBalanceView;
import co.tumipay.payin.application.query.getbalance.port.BalanceReadRepository;
import co.tumipay.payin.application.query.getbalance.port.BalanceReadRepository.NetworkBalance;
import co.tumipay.payin.application.shared.QueryHandler;
import co.tumipay.payin.domain.asset.exception.AssetNotFoundException;
import java.math.BigInteger;
import java.util.List;

public final class GetBalanceHandler implements QueryHandler<GetBalanceQuery, BalanceView> {

    private final BalanceReadRepository balances;

    public GetBalanceHandler(BalanceReadRepository balances) {
        this.balances = balances;
    }

    @Override
    public Class<GetBalanceQuery> queryType() {
        return GetBalanceQuery.class;
    }

    @Override
    public BalanceView handle(GetBalanceQuery query) {
        List<NetworkBalance> networks = balances.find(query.merchantId(), query.asset());
        int decimals = networks.stream().mapToInt(NetworkBalance::decimals).max()
                .orElseThrow(AssetNotFoundException::new);
        BigInteger total = networks.stream()
                .map(balance -> rescale(balance, decimals))
                .reduce(BigInteger.ZERO, BigInteger::add);
        return new BalanceView(
                query.asset().value(), total.toString(), decimals,
                networks.stream()
                        .map(it -> new NetworkBalanceView(it.network(), it.units().toString(), it.decimals()))
                        .toList());
    }

    /** Llevar todo a la mayor escala solo multiplica, así que nunca se pierde precisión. */
    private static BigInteger rescale(NetworkBalance balance, int decimals) {
        return balance.units().multiply(BigInteger.TEN.pow(decimals - balance.decimals()));
    }
}
