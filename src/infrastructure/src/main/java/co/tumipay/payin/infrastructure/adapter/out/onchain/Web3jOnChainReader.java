package co.tumipay.payin.infrastructure.adapter.out.onchain;

import co.tumipay.payin.application.query.getonchaintransaction.OnChainReader;
import co.tumipay.payin.application.query.getonchaintransaction.OnChainTransactionView;
import co.tumipay.payin.application.query.getonchaintransaction.OnChainTransactionView.Status;
import co.tumipay.payin.domain.asset.NetworkCode;
import co.tumipay.payin.domain.shared.DomainException;
import co.tumipay.payin.domain.shared.ErrorCode;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.math.BigInteger;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import okhttp3.OkHttpClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.Request;
import org.web3j.protocol.core.Response;
import org.web3j.protocol.core.methods.response.TransactionReceipt;
import org.web3j.protocol.http.HttpService;

@Component
class Web3jOnChainReader implements OnChainReader {

    private static final Logger log = LoggerFactory.getLogger(Web3jOnChainReader.class);

    private final Map<String, Web3j> nodes;

    Web3jOnChainReader(OnChainProperties properties) {
        OkHttpClient http = new OkHttpClient.Builder().callTimeout(properties.timeout()).build();
        nodes = properties.rpcUrls().entrySet().stream().collect(Collectors.toUnmodifiableMap(
                Map.Entry::getKey, node -> Web3j.build(new HttpService(node.getValue(), http))));
    }

    @Override
    public boolean canRead(NetworkCode network) {
        return nodes.containsKey(network.value());
    }

    @Override
    public Optional<OnChainTransactionView> find(NetworkCode network, String txHash) {
        Web3j node = nodes.get(network.value());
        return ask(network, node.ethGetTransactionReceipt(txHash))
                .getTransactionReceipt()
                .map(receipt -> toView(network, receipt, ask(network, node.ethBlockNumber()).getBlockNumber()));
    }

    private static OnChainTransactionView toView(NetworkCode network, TransactionReceipt receipt, BigInteger head) {
        return new OnChainTransactionView(
                network.value(),
                receipt.getTransactionHash(),
                receipt.isStatusOK() ? Status.SUCCEEDED : Status.REVERTED,
                receipt.getBlockNumber().longValueExact(),
                confirmations(receipt.getBlockNumber(), head),
                Erc20Transfers.in(receipt.getLogs()));
    }

    /**
     * El bloque que la incluye ya cuenta como una. Un servicio público reparte las llamadas entre varios nodos,
     * y el segundo puede ir un poco atrasado; por eso nunca baja de una.
     */
    private static long confirmations(BigInteger block, BigInteger head) {
        return head.subtract(block).add(BigInteger.ONE).max(BigInteger.ONE).longValueExact();
    }

    private static <T extends Response<?>> T ask(NetworkCode network, Request<?, T> request) {
        try {
            T response = request.send();
            if (!response.hasError()) {
                return response;
            }
            throw unavailable(network, request, "RPC error " + response.getError().getCode());
        } catch (DomainException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw unavailable(network, request, e.getClass().getSimpleName());
        }
    }

    /** Sin el mensaje original: puede incluir la dirección del nodo, que a veces lleva una clave. */
    private static DomainException unavailable(NetworkCode network, Request<?, ?> request, String reason) {
        log.atWarn()
                .addKeyValue("network", network.value())
                .addKeyValue("method", request.getMethod())
                .addKeyValue("detail", reason)
                .log("Blockchain node did not answer");
        return new DomainException(ErrorCode.BLOCKCHAIN_UNAVAILABLE, "Blockchain node is not available");
    }

    @PreDestroy
    void close() {
        nodes.values().forEach(Web3j::shutdown);
    }
}
