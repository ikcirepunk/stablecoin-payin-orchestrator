package co.tumipay.payin.domain.ledger;

import co.tumipay.payin.domain.payin.PayinId;
import java.util.Optional;

/** Solo agrega y consulta: el ledger no ofrece forma de modificar un asiento. */
public interface LedgerRepository {

    void append(JournalEntry entry);

    Optional<JournalEntry> findSettlement(PayinId payinId);
}
