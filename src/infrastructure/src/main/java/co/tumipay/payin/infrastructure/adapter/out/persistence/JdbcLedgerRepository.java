package co.tumipay.payin.infrastructure.adapter.out.persistence;

import co.tumipay.payin.domain.asset.model.AssetAmount;
import co.tumipay.payin.domain.asset.model.AssetCode;
import co.tumipay.payin.domain.asset.model.AssetNetworkKey;
import co.tumipay.payin.domain.asset.model.NetworkCode;
import co.tumipay.payin.domain.ledger.enums.AccountType;
import co.tumipay.payin.domain.ledger.enums.Direction;
import co.tumipay.payin.domain.ledger.enums.EntryType;
import co.tumipay.payin.domain.ledger.model.JournalEntry;
import co.tumipay.payin.domain.ledger.model.LedgerAccount;
import co.tumipay.payin.domain.ledger.model.Posting;
import co.tumipay.payin.domain.ledger.port.LedgerRepository;
import co.tumipay.payin.domain.merchant.model.MerchantId;
import co.tumipay.payin.domain.onchain.model.TransferKey;
import co.tumipay.payin.domain.payin.model.PayinId;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** JDBC y no JPA: el ledger solo inserta, y así ninguna entidad administrada puede terminar en un UPDATE. */
@Repository
@Transactional(propagation = Propagation.MANDATORY)
@RequiredArgsConstructor
class JdbcLedgerRepository implements LedgerRepository {

    private final JdbcClient jdbc;

    @Override
    public void append(JournalEntry entry) {
        jdbc.sql("""
                        INSERT INTO journal_entries (
                            id, entry_type, payin_id, onchain_transaction_id, reversed_entry_id, created_at)
                        VALUES (:id, :type, :payin, (
                            SELECT id FROM onchain_transactions
                             WHERE payin_id = :payin AND tx_hash = :txHash AND log_index = :logIndex),
                            :reversed, :createdAt)
                        """)
                .param("id", entry.id())
                .param("type", entry.type().name())
                .param("payin", entry.payinId().value())
                .param("txHash", entry.transfer().txHash())
                .param("logIndex", entry.transfer().logIndex())
                .param("reversed", entry.reversedEntryId())
                .param("createdAt", entry.createdAt().atOffset(ZoneOffset.UTC))
                .update();
        for (Posting posting : entry.postings()) {
            jdbc.sql("""
                            INSERT INTO journal_lines (entry_id, account_id, direction, amount)
                            VALUES (:entry, :account, :direction, :amount)
                            """)
                    .param("entry", entry.id())
                    .param("account", accountId(posting.account()))
                    .param("direction", posting.direction().name())
                    .param("amount", new BigDecimal(posting.amount().units()))
                    .update();
        }
    }

    @Override
    public Optional<JournalEntry> findSettlement(PayinId payinId) {
        return jdbc.sql("""
                        SELECT e.id, e.created_at, t.tx_hash, t.log_index, an.network_code
                          FROM journal_entries e
                          JOIN onchain_transactions t ON t.id = e.onchain_transaction_id
                          JOIN asset_networks an ON an.id = t.asset_network_id
                         WHERE e.payin_id = :payin AND e.entry_type = 'SETTLEMENT'
                        """)
                .param("payin", payinId.value())
                .query((row, index) -> {
                    UUID entryId = row.getObject("id", UUID.class);
                    return new JournalEntry(
                            entryId, EntryType.SETTLEMENT, payinId,
                            new TransferKey(
                                    new NetworkCode(row.getString("network_code")), row.getString("tx_hash"),
                                    row.getInt("log_index")),
                            null, postings(entryId), row.getTimestamp("created_at").toInstant());
                })
                .optional();
    }

    private List<Posting> postings(UUID entryId) {
        return jdbc.sql("""
                        SELECT a.account_type, a.merchant_id, an.asset_code, an.network_code, l.direction, l.amount
                          FROM journal_lines l
                          JOIN ledger_accounts a ON a.id = l.account_id
                          JOIN asset_networks an ON an.id = a.asset_network_id
                         WHERE l.entry_id = :entry ORDER BY l.id
                        """)
                .param("entry", entryId)
                .query(JdbcLedgerRepository::toPosting)
                .list();
    }

    private static Posting toPosting(ResultSet row, int index) throws SQLException {
        UUID merchant = row.getObject("merchant_id", UUID.class);
        LedgerAccount account = new LedgerAccount(
                AccountType.valueOf(row.getString("account_type")),
                merchant == null ? null : new MerchantId(merchant),
                new AssetNetworkKey(
                        new AssetCode(row.getString("asset_code")), new NetworkCode(row.getString("network_code"))));
        return new Posting(
                account, Direction.valueOf(row.getString("direction")),
                new AssetAmount(row.getBigDecimal("amount").toBigIntegerExact()));
    }

    /** La cuenta se crea con su primer movimiento. DO NOTHING tolera que dos pagos la creen a la vez. */
    private UUID accountId(LedgerAccount account) {
        UUID merchant = account.merchantId() == null ? null : account.merchantId().value();
        int assetNetworkId = jdbc.sql(
                        "SELECT id FROM asset_networks WHERE asset_code = :asset AND network_code = :network")
                .param("asset", account.assetNetwork().asset().value())
                .param("network", account.assetNetwork().network().value())
                .query(Integer.class)
                .single();
        jdbc.sql("""
                        INSERT INTO ledger_accounts (id, account_type, merchant_id, asset_network_id)
                        VALUES (:id, :type, CAST(:merchant AS uuid), :assetNetwork)
                        ON CONFLICT ON CONSTRAINT uq_ledger_accounts DO NOTHING
                        """)
                .param("id", UUID.randomUUID())
                .param("type", account.type().name())
                .param("merchant", merchant)
                .param("assetNetwork", assetNetworkId)
                .update();
        return jdbc.sql("""
                        SELECT id FROM ledger_accounts
                         WHERE account_type = :type AND asset_network_id = :assetNetwork
                           AND merchant_id IS NOT DISTINCT FROM CAST(:merchant AS uuid)
                        """)
                .param("type", account.type().name())
                .param("assetNetwork", assetNetworkId)
                .param("merchant", merchant)
                .query(UUID.class)
                .single();
    }
}
