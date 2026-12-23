package co.tumipay.payin.domain.ledger.port;

import co.tumipay.payin.domain.ledger.model.JournalEntry;
import co.tumipay.payin.domain.payin.model.PayinId;
import java.util.Optional;

/** Solo agrega y consulta: el ledger no ofrece forma de modificar un asiento. */
public interface LedgerRepository {

    void append(JournalEntry entry);

    Optional<JournalEntry> findSettlement(PayinId payinId);
}
