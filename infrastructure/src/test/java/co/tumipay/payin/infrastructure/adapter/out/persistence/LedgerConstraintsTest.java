package co.tumipay.payin.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import co.tumipay.payin.application.shared.TransactionRunner;
import co.tumipay.payin.infrastructure.IntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

/** Las garantías del ledger deben resistir incluso un error en el código de la aplicación. */
class LedgerConstraintsTest extends IntegrationTest {

    private static final int USDC_ETHEREUM = 1;
    private static final int USDC_STELLAR = 5;

    @Autowired
    private TransactionRunner transactions;

    private UUID merchant;
    private UUID payin;
    private UUID transaction;

    @BeforeEach
    void setUp() {
        merchant = newMerchant().id().value();
        payin = UUID.randomUUID();
        transaction = UUID.randomUUID();
        UUID payer = UUID.randomUUID();
        jdbc.sql("INSERT INTO payers (id, merchant_id, document_type, document_number, full_name, email) "
                + "VALUES (?, ?, 'CC', '1000', 'Test', 'test@example.com')").params(payer, merchant).update();
        jdbc.sql("INSERT INTO payin_orders (id, merchant_id, merchant_order_id, payer_id, asset_network_id, "
                + "expected_amount, required_confirmations, country_code, webhook_url, status, created_at, expires_at, version) "
                + "VALUES (?, ?, 'ORDER-1', ?, 1, 100, 1, 'CO', 'https://merchant.example', 'CONFIRMED', now(), "
                + "now() + interval '1 hour', 0)").params(payin, merchant, payer).update();
        jdbc.sql("INSERT INTO onchain_transactions (id, payin_id, asset_network_id, tx_hash, log_index, from_address, "
                + "to_address, amount, block_number, confirmations, status, allocated, last_event_at) "
                + "VALUES (?, ?, 1, ?, 0, 'a', 'b', 100, 1, 1, 'OBSERVED', true, now())")
                .params(transaction, payin, transaction.toString()).update();
    }

    private UUID account(String type, int assetNetwork) {
        return jdbc.sql("INSERT INTO ledger_accounts (id, account_type, merchant_id, asset_network_id) "
                        + "VALUES (?, ?, ?, ?) ON CONFLICT ON CONSTRAINT uq_ledger_accounts "
                        + "DO UPDATE SET asset_network_id = excluded.asset_network_id RETURNING id")
                .params(UUID.randomUUID(), type, "CUSTODY".equals(type) ? null : merchant, assetNetwork)
                .query(UUID.class).single();
    }

    private UUID post(long debit, long credit, int creditNetwork) {
        return transactions.inTransaction(() -> {
            UUID entry = insertEntry();
            line(entry, account("CUSTODY", USDC_ETHEREUM), "DEBIT", debit);
            line(entry, account("MERCHANT_BALANCE", creditNetwork), "CREDIT", credit);
            return entry;
        });
    }

    private UUID insertEntry() {
        UUID entry = UUID.randomUUID();
        jdbc.sql("INSERT INTO journal_entries (id, entry_type, payin_id, onchain_transaction_id, created_at) "
                + "VALUES (?, 'SETTLEMENT', ?, ?, now())").params(entry, payin, transaction).update();
        return entry;
    }

    private void line(UUID entry, UUID account, String direction, long amount) {
        jdbc.sql("INSERT INTO journal_lines (entry_id, account_id, direction, amount) VALUES (?, ?, ?, ?)")
                .params(entry, account, direction, amount).update();
    }

    @Test
    void acceptsABalancedEntry() {
        assertThatCode(() -> post(100, 100, USDC_ETHEREUM)).doesNotThrowAnyException();
    }

    @Test
    void rejectsInvalidEntriesWhenTheTransactionCommits() {
        assertThatThrownBy(() -> post(100, 99, USDC_ETHEREUM)).hasStackTraceContaining("is not balanced");
        assertThatThrownBy(() -> post(100, 100, USDC_STELLAR)).hasStackTraceContaining("is not balanced");
        assertThatThrownBy(() -> transactions.inTransaction(this::insertEntry)).hasStackTraceContaining("is not balanced");
    }

    @Test
    void rejectsASecondSettlementOfTheSameOrder() {
        post(100, 100, USDC_ETHEREUM);
        assertThatThrownBy(() -> post(100, 100, USDC_ETHEREUM))
                .hasStackTraceContaining("uq_journal_entries_settlement");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "UPDATE journal_lines SET amount = 1", "DELETE FROM journal_lines", "TRUNCATE journal_lines",
        "UPDATE journal_entries SET created_at = now()", "DELETE FROM journal_entries",
        "TRUNCATE journal_entries CASCADE"})
    void rejectsAnyChangeToHistory(String statement) {
        post(100, 100, USDC_ETHEREUM);
        assertThatThrownBy(() -> jdbc.sql(statement).update()).hasStackTraceContaining("append-only");
    }
}
