CREATE TABLE onchain_transactions (
    id               UUID PRIMARY KEY,
    payin_id         UUID           NOT NULL REFERENCES payin_orders (id),
    asset_network_id INTEGER        NOT NULL REFERENCES asset_networks (id),
    tx_hash          VARCHAR(66)    NOT NULL,
    log_index        INTEGER        NOT NULL CHECK (log_index >= 0),
    from_address     VARCHAR(128)   NOT NULL,
    to_address       VARCHAR(128)   NOT NULL,
    amount           NUMERIC(78, 0) NOT NULL CHECK (amount > 0),
    block_number     BIGINT         NOT NULL CHECK (block_number >= 0),
    confirmations    INTEGER        NOT NULL CHECK (confirmations >= 0),
    status           VARCHAR(20)    NOT NULL CHECK (status IN ('OBSERVED', 'REORGED')),
    allocated        BOOLEAN        NOT NULL,
    last_event_at    TIMESTAMPTZ    NOT NULL,
    CONSTRAINT uq_onchain_transactions_transfer UNIQUE (asset_network_id, tx_hash, log_index)
);

CREATE INDEX ix_onchain_transactions_payin ON onchain_transactions (payin_id);
-- Una orden tiene como máximo un pago.
CREATE UNIQUE INDEX uq_onchain_transactions_allocated ON onchain_transactions (payin_id) WHERE allocated;

CREATE TABLE payin_status_history (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    payin_id               UUID        NOT NULL REFERENCES payin_orders (id),
    from_status            VARCHAR(20),
    to_status              VARCHAR(20) NOT NULL,
    reason                 VARCHAR(40),
    onchain_transaction_id UUID REFERENCES onchain_transactions (id),
    occurred_at            TIMESTAMPTZ NOT NULL
);

CREATE INDEX ix_payin_status_history_payin ON payin_status_history (payin_id, id);

-- Inbox: guarda el evento tal como llegó. Red, activo y direcciones no se referencian,
-- porque un evento desconocido también debe quedar registrado.
CREATE TABLE custody_events (
    id                     UUID PRIMARY KEY,
    provider               VARCHAR(40)    NOT NULL,
    provider_event_id      VARCHAR(128)   NOT NULL,
    event_type             VARCHAR(40)    NOT NULL CHECK (event_type IN (
        'TRANSFER_DETECTED', 'CONFIRMATIONS_UPDATED', 'TRANSFER_REORGED')),
    network_code           VARCHAR(20)    NOT NULL,
    tx_hash                VARCHAR(66)    NOT NULL,
    log_index              INTEGER        NOT NULL,
    from_address           VARCHAR(128)   NOT NULL,
    to_address             VARCHAR(128)   NOT NULL,
    asset_reference        VARCHAR(128)   NOT NULL,
    amount                 NUMERIC(78, 0) NOT NULL,
    block_number           BIGINT         NOT NULL,
    confirmations          INTEGER        NOT NULL,
    occurred_at            TIMESTAMPTZ    NOT NULL,
    raw_payload            JSONB          NOT NULL,
    status                 VARCHAR(20)    NOT NULL DEFAULT 'PENDING' CHECK (status IN (
        'PENDING', 'PROCESSED', 'UNMATCHED', 'FAILED')),
    attempts               INTEGER        NOT NULL DEFAULT 0,
    next_attempt_at        TIMESTAMPTZ    NOT NULL DEFAULT now(),
    last_error             VARCHAR(500),
    onchain_transaction_id UUID REFERENCES onchain_transactions (id),
    received_at            TIMESTAMPTZ    NOT NULL DEFAULT now(),
    processed_at           TIMESTAMPTZ,
    CONSTRAINT uq_custody_events_provider_event UNIQUE (provider, provider_event_id)
);

CREATE INDEX ix_custody_events_pending ON custody_events (next_attempt_at) WHERE status = 'PENDING';
