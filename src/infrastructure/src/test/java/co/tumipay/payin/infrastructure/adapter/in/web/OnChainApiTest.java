package co.tumipay.payin.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import co.tumipay.payin.infrastructure.IntegrationTest;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Un nodo local responde como Sepolia: el recibo es el de una transferencia real de USDC de prueba. */
class OnChainApiTest extends IntegrationTest {

    private static final String TX = "0xe951837f5203f2fa18f236652bd6e87a8b716b5e0470a1f0f4694d391c1de422";
    private static final String USDC = "0x1c7d4b196cb0c7b01d743fbc6116a902379c7238";
    private static final String TRANSFER = "0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef";
    private static final String FROM = "0x000000000000000000000000d3c5967d94d79f17bdc493401c33f7e8897c5f81";
    private static final String TO = "0x000000000000000000000000000000000000000000000000000000000000dead";
    private static final String HALF_USDC = "0x000000000000000000000000000000000000000000000000000000000007a120";
    private static final long BLOCK = 0xbd17d2;

    private static final HttpServer NODE = startNode();

    private static volatile String receipt;
    private static volatile String head;
    private static volatile int httpStatus;

    private String apiKey;

    private static HttpServer startNode() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            server.createContext("/", OnChainApiTest::answer);
            server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void answer(HttpExchange exchange) throws IOException {
        String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        String result = request.contains("eth_blockNumber") ? head : receipt;
        byte[] body = "{\"jsonrpc\":\"2.0\",\"id\":1,%s}".formatted(result).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(httpStatus, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }

    @DynamicPropertySource
    static void useTheLocalNode(DynamicPropertyRegistry registry) {
        registry.add("SEPOLIA_RPC_URL", () -> "http://127.0.0.1:" + NODE.getAddress().getPort());
    }

    @AfterAll
    static void stopNode() {
        NODE.stop(0);
    }

    @BeforeEach
    void setUp() {
        httpStatus = 200;
        head = block(BLOCK + 9);
        receipt = receipt("0x1", log(USDC, HALF_USDC, "0x11f", TRANSFER, FROM, TO));
        apiKey = newMerchant().apiKey();
    }

    private static String block(long number) {
        return "\"result\":\"0x%x\"".formatted(number);
    }

    private static String receipt(String status, String... logs) {
        return """
                "result":{"type":"0x2","status":"%s","transactionHash":"%s","transactionIndex":"0x62",
                 "blockHash":"0x51825604052e1455980558be725426877cc2405377b41a5d471f833ac3f6a0b1",
                 "blockNumber":"0x%x","gasUsed":"0xd18b","cumulativeGasUsed":"0x259e427","contractAddress":null,
                 "from":"0xd3c5967d94d79f17bdc493401c33f7e8897c5f81","to":"%s","logs":[%s]}
                """.formatted(status, TX, BLOCK, USDC, String.join(",", logs));
    }

    private static String log(String contract, String data, String index, String... topics) {
        return """
                {"address":"%s","topics":["%s"],"data":"%s","logIndex":"%s","blockNumber":"0x%x",
                 "transactionHash":"%s","transactionIndex":"0x62","removed":false}
                """.formatted(contract, String.join("\",\"", topics), data, index, BLOCK, TX);
    }

    private Response get(String network, String txHash) {
        return exchange(http.get().uri("/v1/onchain/{network}/transactions/{tx}", network, txHash)
                .header("X-Api-Key", apiKey));
    }

    @Test
    void readsTheTransferAndItsConfirmations() {
        Response result = get("ETHEREUM_SEPOLIA", TX);

        assertThat(result.status()).isEqualTo(200);
        assertThat(result.data()).isEqualTo(json.readTree("""
                {"network": "ETHEREUM_SEPOLIA", "tx_hash": "%s", "status": "SUCCEEDED", "block_number": 12392402,
                 "confirmations": 10, "transfers": [{"log_index": 287, "contract": "%s",
                 "from_address": "0xd3c5967d94d79f17bdc493401c33f7e8897c5f81",
                 "to_address": "0x000000000000000000000000000000000000dead", "amount": "500000"}]}
                """.formatted(TX, USDC)));
    }

    @Test
    void ignoresLogsThatAreNotErc20Transfers() {
        String nft = log(USDC, "0x", "0x1", TRANSFER, FROM, TO, HALF_USDC);
        String approval = log(USDC, HALF_USDC, "0x2", "0x" + "8".repeat(64), FROM, TO);
        receipt = receipt("0x1", nft, approval, log(USDC, HALF_USDC, "0x3", TRANSFER, FROM, TO));

        assertThat(get("ETHEREUM_SEPOLIA", TX).data().get("transfers").valueStream()
                .map(transfer -> transfer.get("log_index").asInt())).containsExactly(3);
    }

    @Test
    void showsATransactionRejectedByItsContract() {
        receipt = receipt("0x0");
        assertThat(get("ETHEREUM_SEPOLIA", TX).data().get("status").asString()).isEqualTo("REVERTED");
    }

    @Test
    void aNodeThatLagsBehindNeverGivesLessThanOneConfirmation() {
        head = block(BLOCK - 2);
        assertThat(get("ETHEREUM_SEPOLIA", TX).data().get("confirmations").asInt()).isOne();
    }

    @Test
    void reportsATransactionThatIsNotInABlock() {
        receipt = "\"result\":null";
        assertError(get("ETHEREUM_SEPOLIA", TX), 404, "304");
    }

    @Test
    void reportsANetworkWithoutANode() {
        assertError(get("STELLAR", TX), 404, "303");
    }

    @Test
    void rejectsAnInvalidHash() {
        assertError(get("ETHEREUM_SEPOLIA", "0x123"), 400, "100");
    }

    @Test
    void reportsANodeThatFails() {
        receipt = "\"error\":{\"code\":-32005,\"message\":\"limit exceeded\"}";
        assertError(get("ETHEREUM_SEPOLIA", TX), 503, "910");
        httpStatus = 502;
        assertError(get("ETHEREUM_SEPOLIA", TX), 503, "910");
    }

    @Test
    void requiresTheMerchantKey() {
        assertError(exchange(http.get().uri("/v1/onchain/ETHEREUM_SEPOLIA/transactions/" + TX)), 401, "200");
    }
}
