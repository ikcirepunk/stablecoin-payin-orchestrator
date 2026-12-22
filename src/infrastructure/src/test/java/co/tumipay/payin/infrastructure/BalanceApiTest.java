package co.tumipay.payin.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

class BalanceApiTest extends FlowTest {

    private TestMerchant merchant;

    @BeforeEach
    void setUp() {
        processPending();
        merchant = newMerchant();
    }

    private MvcTestResult balance(String apiKey, String asset) {
        return mvc.get().uri("/v1/balances/{asset}", asset).header("X-Api-Key", apiKey).exchange();
    }

    private JsonNode balance() {
        return body(balance(merchant.apiKey(), "USDC")).get("data");
    }

    private String balanceOn(String network) {
        return balance().get("networks").valueStream()
                .filter(it -> it.get("network").asString().equals(network))
                .findFirst().orElseThrow().get("balance").asString();
    }

    private Event pay(String network, String amount, int confirmations) {
        Order order = newOrder(merchant, network, amount);
        Event payment = Event.detected(order, randomTxHash())
                .network(network).amount(amount).confirmations(confirmations);
        deliver(payment);
        assertStatus(order, "SETTLED", null);
        return payment;
    }

    @Test
    void addsNetworksInTheLargestScale() {
        pay("ETHEREUM", "1500000", 64);
        pay("STELLAR", "20000001", 1);

        JsonNode balance = balance();
        assertThat(balance.get("asset").asString()).isEqualTo("USDC");
        assertThat(balance.get("decimals").asInt()).isEqualTo(7);
        assertThat(balance.get("total").isString()).isTrue();
        assertThat(balance.get("total").asString()).isEqualTo("35000001");
        assertThat(balanceOn("ETHEREUM")).isEqualTo("1500000");
        assertThat(balanceOn("STELLAR")).isEqualTo("20000001");
        assertThat(balanceOn("POLYGON")).isEqualTo("0");
    }

    @Test
    void aReversalLeavesNoBalance() {
        Event payment = pay("ETHEREUM", "1500000", 64);
        deliver(payment.reorged());
        assertThat(balanceOn("ETHEREUM")).isEqualTo("0");
    }

    @Test
    void showsOnlyTheBalanceOfTheMerchant() {
        pay("ETHEREUM", "1500000", 64);
        JsonNode other = body(balance(newMerchant().apiKey(), "USDC")).get("data");
        assertThat(other.get("total").asString()).isEqualTo("0");
    }

    @Test
    void reportsUnknownAssetsAndMerchants() {
        assertError(balance(merchant.apiKey(), "DOGE"), 404, "302");
        assertError(balance(merchant.apiKey(), "usdc"), 400, "100");
        assertError(balance("unknown", "USDC"), 401, "200");
    }

    private void assertError(MvcTestResult result, int status, String code) {
        assertThat(result).hasStatus(status);
        assertThat(body(result).get("code").asString()).isEqualTo(code);
    }
}
