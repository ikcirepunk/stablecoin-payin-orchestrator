package co.tumipay.payin.domain.ledger;

import co.tumipay.payin.domain.asset.AssetNetworkKey;
import co.tumipay.payin.domain.onchain.OnChainTransfer;
import co.tumipay.payin.domain.onchain.TransferKey;
import co.tumipay.payin.domain.payin.PayinId;
import co.tumipay.payin.domain.payin.PayinOrder;
import co.tumipay.payin.domain.shared.Check;
import co.tumipay.payin.domain.shared.DomainException;
import co.tumipay.payin.domain.shared.ErrorCode;
import java.math.BigInteger;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Asiento inmutable y balanceado. {@code reversedEntryId} solo existe en los reversos. */
public record JournalEntry(
        UUID id,
        EntryType type,
        PayinId payinId,
        TransferKey transfer,
        UUID reversedEntryId,
        List<Posting> postings,
        Instant createdAt) {

    public JournalEntry {
        Check.required("entry_id", id);
        Check.required("entry_type", type);
        Check.required("payin_id", payinId);
        Check.required("transfer", transfer);
        Check.required("created_at", createdAt);
        postings = List.copyOf(Check.required("postings", postings));
        if ((type == EntryType.REVERSAL) != (reversedEntryId != null)) {
            throw new DomainException(ErrorCode.INVALID_VALUE, "Only a reversal must reference another entry");
        }
        requireBalanced(postings);
    }

    /** Débito a la custodia del activo y crédito al saldo del comercio. */
    public static JournalEntry settlement(PayinOrder order, OnChainTransfer payment, Instant now) {
        AssetNetworkKey assetNetwork = order.details().assetNetwork();
        return new JournalEntry(
                UUID.randomUUID(), EntryType.SETTLEMENT, order.id(), payment.key(), null,
                List.of(
                        new Posting(LedgerAccount.custody(assetNetwork), Direction.DEBIT, payment.amount()),
                        new Posting(
                                LedgerAccount.merchantBalance(order.details().merchantId(), assetNetwork),
                                Direction.CREDIT, payment.amount())),
                now);
    }

    public JournalEntry reverse(Instant now) {
        if (type == EntryType.REVERSAL) {
            throw new DomainException(ErrorCode.INVALID_VALUE, "A reversal cannot be reversed");
        }
        return new JournalEntry(
                UUID.randomUUID(), EntryType.REVERSAL, payinId, transfer, id,
                postings.stream().map(Posting::inverted).toList(), now);
    }

    private static void requireBalanced(List<Posting> postings) {
        boolean singleAssetNetwork =
                postings.stream().map(posting -> posting.account().assetNetwork()).distinct().count() == 1;
        boolean balanced = total(postings, Direction.DEBIT).equals(total(postings, Direction.CREDIT));
        if (postings.size() < 2 || !singleAssetNetwork || !balanced) {
            throw new DomainException(
                    ErrorCode.UNBALANCED_ENTRY,
                    "An entry needs at least two postings of one asset and network with equal debits and credits");
        }
    }

    private static BigInteger total(List<Posting> postings, Direction direction) {
        return postings.stream()
                .filter(posting -> posting.direction() == direction)
                .map(posting -> posting.amount().units())
                .reduce(BigInteger.ZERO, BigInteger::add);
    }
}
