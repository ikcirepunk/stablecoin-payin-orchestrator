package co.tumipay.payin.domain.ledger;

import static co.tumipay.payin.domain.payin.PayinOrderFixture.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import co.tumipay.payin.domain.asset.AssetCode;
import co.tumipay.payin.domain.asset.AssetNetworkKey;
import co.tumipay.payin.domain.asset.NetworkCode;
import co.tumipay.payin.domain.payin.PayinOrder;
import co.tumipay.payin.domain.shared.DomainException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class JournalEntryTest {

    private static final AssetNetworkKey USDC_STELLAR =
            new AssetNetworkKey(new AssetCode("USDC"), new NetworkCode("STELLAR"));

    private static JournalEntry settlement() {
        PayinOrder order = confirmed();
        return JournalEntry.settlement(order, order.settle(T0), T0);
    }

    private static JournalEntry entryWith(Posting... postings) {
        JournalEntry base = settlement();
        return new JournalEntry(
                UUID.randomUUID(), EntryType.SETTLEMENT, base.payinId(), base.transfer(), null, List.of(postings), T0);
    }

    @Test
    void debitsCustodyAndCreditsTheMerchant() {
        assertThat(settlement().postings())
                .extracting(posting -> posting.account().type(), Posting::direction, Posting::amount)
                .containsExactly(
                        tuple(AccountType.CUSTODY, Direction.DEBIT, amount(EXPECTED)),
                        tuple(AccountType.MERCHANT_BALANCE, Direction.CREDIT, amount(EXPECTED)));
    }

    @Test
    void aReversalInvertsEveryPostingAndReferencesTheOriginal() {
        JournalEntry original = settlement();
        JournalEntry reversal = original.reverse(T0);

        assertThat(reversal.reversedEntryId()).isEqualTo(original.id());
        assertThat(reversal.postings()).containsExactlyElementsOf(
                original.postings().stream().map(Posting::inverted).toList());
        assertThatThrownBy(() -> reversal.reverse(T0)).isInstanceOf(DomainException.class);
    }

    @Test
    void rejectsUnbalancedPostings() {
        LedgerAccount custody = LedgerAccount.custody(USDC_ETHEREUM);
        assertThatThrownBy(() -> entryWith(
                new Posting(custody, Direction.DEBIT, amount(10)),
                new Posting(custody, Direction.CREDIT, amount(9)))).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> entryWith(new Posting(custody, Direction.DEBIT, amount(10))))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void rejectsPostingsFromDifferentNetworks() {
        assertThatThrownBy(() -> entryWith(
                new Posting(LedgerAccount.custody(USDC_ETHEREUM), Direction.DEBIT, amount(10)),
                new Posting(LedgerAccount.custody(USDC_STELLAR), Direction.CREDIT, amount(10))))
                .isInstanceOf(DomainException.class);
    }
}
