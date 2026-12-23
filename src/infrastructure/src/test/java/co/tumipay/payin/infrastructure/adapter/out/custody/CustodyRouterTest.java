package co.tumipay.payin.infrastructure.adapter.out.custody;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import co.tumipay.payin.domain.asset.model.AssetCode;
import co.tumipay.payin.domain.asset.model.AssetNetworkKey;
import co.tumipay.payin.domain.asset.model.NetworkCode;
import co.tumipay.payin.domain.custody.exception.CustodyRejectedException;
import co.tumipay.payin.domain.custody.exception.CustodyUnavailableException;
import co.tumipay.payin.domain.custody.model.DepositAddress;
import co.tumipay.payin.domain.custody.model.DepositAddressRequest;
import co.tumipay.payin.domain.payin.model.PayinId;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CustodyRouterTest {

    private static final int WINDOW = 4;

    private static CustodyRouter router(Map<String, String> providers) {
        return router(providers, new SimulatedCustodyAdapter());
    }

    private static CustodyRouter router(Map<String, String> providers, CustodyAdapter adapter) {
        return new CustodyRouter(List.of(adapter), new CustodyProperties(
                providers, new CustodyProperties.Resilience(2, Duration.ofMillis(1), WINDOW, Duration.ofMinutes(1))));
    }

    /** Falla con {@code error} las primeras {@code failures} llamadas. */
    private static final class FlakyAdapter implements CustodyAdapter {
        private final int failures;
        private final RuntimeException error;
        private int calls;

        FlakyAdapter(int failures, RuntimeException error) {
            this.failures = failures;
            this.error = error;
        }

        @Override
        public String name() {
            return "flaky";
        }

        @Override
        public DepositAddress createDepositAddress(DepositAddressRequest request) {
            if (++calls <= failures) {
                throw error;
            }
            return new SimulatedCustodyAdapter().createDepositAddress(request);
        }
    }

    @Test
    void retriesATemporaryFailure() {
        FlakyAdapter adapter = new FlakyAdapter(1, new CustodyUnavailableException("down", null));
        assertThat(router(Map.of("POLYGON", "flaky"), adapter).createDepositAddress(request("POLYGON"))).isNotNull();
        assertThat(adapter.calls).isEqualTo(2);
    }

    @Test
    void doesNotRetryARejection() {
        FlakyAdapter adapter = new FlakyAdapter(1, new CustodyRejectedException("rejected"));
        assertThatThrownBy(() -> router(Map.of("POLYGON", "flaky"), adapter).createDepositAddress(request("POLYGON")))
                .isInstanceOf(CustodyRejectedException.class);
        assertThat(adapter.calls).isOne();
    }

    @Test
    void stopsCallingAProviderThatKeepsFailing() {
        FlakyAdapter adapter = new FlakyAdapter(Integer.MAX_VALUE, new IllegalStateException("down"));
        CustodyRouter router = router(Map.of("POLYGON", "flaky"), adapter);
        for (int i = 0; i < WINDOW; i++) {
            assertThatThrownBy(() -> router.createDepositAddress(request("POLYGON")))
                    .isInstanceOf(CustodyUnavailableException.class);
        }
        assertThat(adapter.calls).isEqualTo(WINDOW);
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
