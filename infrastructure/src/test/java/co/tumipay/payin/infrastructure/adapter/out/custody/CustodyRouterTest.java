package co.tumipay.payin.infrastructure.adapter.out.custody;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import co.tumipay.payin.domain.asset.AssetCode;
import co.tumipay.payin.domain.asset.AssetNetworkKey;
import co.tumipay.payin.domain.asset.NetworkCode;
import co.tumipay.payin.domain.custody.CustodyUnavailableException;
import co.tumipay.payin.domain.custody.DepositAddressRequest;
import co.tumipay.payin.domain.payin.PayinId;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CustodyRouterTest {

    private static CustodyRouter router(Map<String, String> providers) {
        return new CustodyRouter(List.of(new SimulatedCustodyAdapter()), new CustodyProperties(providers));
    }

    private static DepositAddressRequest request(String network) {
        return new DepositAddressRequest(
                PayinId.random(), new AssetNetworkKey(new AssetCode("USDC"), new NetworkCode(network)));
    }

    @Test
    void returnsTheSameAddressForTheSameOrder() {
        CustodyRouter router = router(Map.of("POLYGON", "simulated"));
        DepositAddressRequest request = request("POLYGON");

        assertThat(router.createDepositAddress(request)).isEqualTo(router.createDepositAddress(request));
        assertThat(router.createDepositAddress(request)).isNotEqualTo(router.createDepositAddress(request("POLYGON")));
    }

    @Test
    void refusesToStartWithAnUnknownProvider() {
        assertThatThrownBy(() -> router(Map.of("POLYGON", "other"))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aNetworkWithoutProviderIsATemporaryFailure() {
        assertThatThrownBy(() -> router(Map.of()).createDepositAddress(request("POLYGON")))
                .isInstanceOf(CustodyUnavailableException.class);
    }
}
