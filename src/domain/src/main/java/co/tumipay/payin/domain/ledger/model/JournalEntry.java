package co.tumipay.payin.domain.ledger.model;

import co.tumipay.payin.domain.asset.model.AssetNetworkKey;
import co.tumipay.payin.domain.ledger.enums.Direction;
import co.tumipay.payin.domain.ledger.enums.EntryType;
import co.tumipay.payin.domain.ledger.exception.InvalidReversalException;
import co.tumipay.payin.domain.ledger.exception.UnbalancedEntryException;
import co.tumipay.payin.domain.onchain.model.OnChainTransfer;
import co.tumipay.payin.domain.onchain.model.TransferKey;
import co.tumipay.payin.domain.payin.model.PayinId;
import co.tumipay.payin.domain.payin.model.PayinOrder;
import co.tumipay.payin.domain.shared.Check;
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
            throw new InvalidReversalException("Only a reversal must reference another entry");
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
            throw new InvalidReversalException("A reversal cannot be reversed");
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
            throw new UnbalancedEntryException();
        }
    }

    private static BigInteger total(List<Posting> postings, Direction direction) {
        return postings.stream()
                .filter(posting -> posting.direction() == direction)
                .map(posting -> posting.amount().units())
                .reduce(BigInteger.ZERO, BigInteger::add);
    }
}
