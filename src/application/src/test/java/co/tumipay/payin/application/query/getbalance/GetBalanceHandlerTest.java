package co.tumipay.payin.application.query.getbalance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import co.tumipay.payin.application.query.getbalance.port.BalanceReadRepository.NetworkBalance;
import co.tumipay.payin.domain.asset.exception.AssetNotFoundException;
import co.tumipay.payin.domain.asset.model.AssetCode;
import co.tumipay.payin.domain.merchant.model.MerchantId;
import java.math.BigInteger;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GetBalanceHandlerTest {

    private static BalanceView balanceOf(NetworkBalance... networks) {
        return new GetBalanceHandler((merchant, asset) -> List.of(networks))
                .handle(new GetBalanceQuery(new MerchantId(UUID.randomUUID()), new AssetCode("USDC")));
    }

    @Test
    void keepsEveryUnitWhenScalesDiffer() {
        BigInteger huge = BigInteger.TEN.pow(60).add(BigInteger.ONE);
        BalanceView balance = balanceOf(
                new NetworkBalance("A", 0, huge), new NetworkBalance("B", 18, BigInteger.ONE));
        assertThat(balance.decimals()).isEqualTo(18);
        assertThat(balance.total()).isEqualTo("1" + "0".repeat(59) + "1" + "0".repeat(17) + "1");
    }

    @Test
    void subtractsANegativeBalance() {
        assertThat(balanceOf(
                new NetworkBalance("A", 6, BigInteger.valueOf(-2)), new NetworkBalance("B", 7, BigInteger.valueOf(5)))
                .total()).isEqualTo("-15");
    }

    @Test
    void rejectsAnUnknownAsset() {
        assertThatThrownBy(() -> balanceOf()).isInstanceOf(AssetNotFoundException.class);
    }
}
