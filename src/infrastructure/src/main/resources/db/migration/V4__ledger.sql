CREATE TABLE ledger_accounts (
    id               UUID PRIMARY KEY,
    account_type     VARCHAR(20) NOT NULL CHECK (account_type IN ('CUSTODY', 'MERCHANT_BALANCE')),
    merchant_id      UUID REFERENCES merchants (id),
    asset_network_id INTEGER     NOT NULL REFERENCES asset_networks (id),
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_ledger_accounts_owner CHECK ((account_type = 'MERCHANT_BALANCE') = (merchant_id IS NOT NULL)),
    CONSTRAINT uq_ledger_accounts UNIQUE NULLS NOT DISTINCT (account_type, merchant_id, asset_network_id)
);

CREATE TABLE journal_entries (
    id                     UUID PRIMARY KEY,
    entry_type             VARCHAR(20) NOT NULL CHECK (entry_type IN ('SETTLEMENT', 'REVERSAL')),
    payin_id               UUID        NOT NULL REFERENCES payin_orders (id),
    onchain_transaction_id UUID        NOT NULL REFERENCES onchain_transactions (id),
    reversed_entry_id      UUID REFERENCES journal_entries (id),
    created_at             TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_journal_entries_reversal CHECK ((entry_type = 'REVERSAL') = (reversed_entry_id IS NOT NULL)),
    CONSTRAINT uq_journal_entries_reversal UNIQUE (reversed_entry_id)
);

-- Última barrera contra la doble acreditación: una orden se acredita una sola vez.
CREATE UNIQUE INDEX uq_journal_entries_settlement ON journal_entries (payin_id) WHERE entry_type = 'SETTLEMENT';

CREATE TABLE journal_lines (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    entry_id   UUID           NOT NULL REFERENCES journal_entries (id),
    account_id UUID           NOT NULL REFERENCES ledger_accounts (id),
    direction  VARCHAR(6)     NOT NULL CHECK (direction IN ('DEBIT', 'CREDIT')),
    amount     NUMERIC(78, 0) NOT NULL CHECK (amount > 0)
);

CREATE INDEX ix_journal_lines_entry ON journal_lines (entry_id);
CREATE INDEX ix_journal_lines_account ON journal_lines (account_id);

CREATE FUNCTION reject_ledger_change() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'The ledger is append-only: % on % is not allowed', TG_OP, TG_TABLE_NAME
        USING ERRCODE = 'restrict_violation';
END;
$$;

CREATE TRIGGER journal_entries_append_only BEFORE UPDATE OR DELETE OR TRUNCATE ON journal_entries
    FOR EACH STATEMENT EXECUTE FUNCTION reject_ledger_change();
CREATE TRIGGER journal_lines_append_only BEFORE UPDATE OR DELETE OR TRUNCATE ON journal_lines
    FOR EACH STATEMENT EXECUTE FUNCTION reject_ledger_change();

CREATE FUNCTION require_balanced_entry() RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE
    checked_entry UUID;
    lines         INTEGER;
    scales        INTEGER;
    difference    NUMERIC;
BEGIN
    IF TG_TABLE_NAME = 'journal_entries' THEN
        checked_entry := NEW.id;
    ELSE
        checked_entry := NEW.entry_id;
    END IF;

    SELECT count(*),
           count(DISTINCT a.asset_network_id),
           coalesce(sum(CASE l.direction WHEN 'DEBIT' THEN l.amount ELSE -l.amount END), 0)
      INTO lines, scales, difference
      FROM journal_lines l
      JOIN ledger_accounts a ON a.id = l.account_id
     WHERE l.entry_id = checked_entry;

    IF lines < 2 OR scales <> 1 OR difference <> 0 THEN
        RAISE EXCEPTION 'Journal entry % is not balanced', checked_entry USING ERRCODE = 'check_violation';
    END IF;
    RETURN NULL;
END;
$$;

-- Diferidos: el asiento se verifica completo, al confirmar la transacción.
CREATE CONSTRAINT TRIGGER journal_entries_balanced AFTER INSERT ON journal_entries
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION require_balanced_entry();
CREATE CONSTRAINT TRIGGER journal_lines_balanced AFTER INSERT ON journal_lines
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION require_balanced_entry();
