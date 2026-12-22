package co.tumipay.payin.infrastructure.adapter.out.custody;

import co.tumipay.payin.domain.custody.CustodyProvider;
import co.tumipay.payin.domain.custody.CustodyRejectedException;
import co.tumipay.payin.domain.custody.CustodyUnavailableException;
import co.tumipay.payin.domain.custody.DepositAddress;
import co.tumipay.payin.domain.custody.DepositAddressRequest;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Elige el proveedor según la red. Un proveedor desconocido en la configuración impide el arranque. */
@Component
class CustodyRouter implements CustodyProvider {

    private static final Logger log = LoggerFactory.getLogger(CustodyRouter.class);

    private final Map<String, CustodyAdapter> adapterByNetwork = new HashMap<>();
    private final Map<String, ResilientCall> callByProvider = new HashMap<>();

    CustodyRouter(List<CustodyAdapter> adapters, CustodyProperties properties) {
        Map<String, CustodyAdapter> byName =
                adapters.stream().collect(Collectors.toMap(CustodyAdapter::name, Function.identity()));
        properties.providers().forEach((network, provider) -> {
            CustodyAdapter adapter = byName.get(provider);
            if (adapter == null) {
                throw new IllegalStateException("Unknown custody provider '" + provider + "' for network " + network);
            }
            adapterByNetwork.put(network, adapter);
            callByProvider.computeIfAbsent(provider, name -> new ResilientCall(name, properties.resilience()));
        });
    }

    @Override
    public DepositAddress createDepositAddress(DepositAddressRequest request) {
        String network = request.assetNetwork().network().value();
        try {
            CustodyAdapter adapter = adapterByNetwork.get(network);
            if (adapter == null) {
                throw new IllegalStateException("No custody provider configured for network " + network);
            }
            return callByProvider.get(adapter.name()).execute(() -> adapter.createDepositAddress(request));
        } catch (CustodyRejectedException e) {
            logFailure(request, "Custody rejected the deposit address request", e);
            throw e;
        } catch (CustodyUnavailableException e) {
            logFailure(request, "Custody is unavailable", e);
            throw e;
        } catch (CallNotPermittedException e) {
            logFailure(request, "Custody calls are paused after repeated failures", e);
            throw new CustodyUnavailableException("Custody calls are paused", e);
        } catch (RuntimeException e) {
            logFailure(request, "Custody failed unexpectedly", e);
            throw new CustodyUnavailableException("Custody failed unexpectedly", e);
        }
    }

    private static void logFailure(DepositAddressRequest request, String message, RuntimeException cause) {
        log.atWarn()
                .addKeyValue("payin_id", request.payinId().value())
                .addKeyValue("network", request.assetNetwork().network().value())
                .setCause(cause)
                .log(message);
    }
}
