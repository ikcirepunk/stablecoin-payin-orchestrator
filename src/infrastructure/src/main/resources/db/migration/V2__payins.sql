CREATE TABLE payin_orders (
    id                     UUID PRIMARY KEY,
    merchant_id            UUID          NOT NULL REFERENCES merchants (id),
    merchant_order_id      VARCHAR(64)   NOT NULL,
    payer_id               UUID          NOT NULL REFERENCES payers (id),
    payer_wallet_address   VARCHAR(128),
    asset_network_id       INTEGER       NOT NULL REFERENCES asset_networks (id),
    expected_amount        NUMERIC(78, 0) NOT NULL CHECK (expected_amount > 0),
    -- Copia del umbral al crear la orden: cambiar la red no altera órdenes en curso.
    required_confirmations INTEGER       NOT NULL CHECK (required_confirmations >= 1),
    country_code           CHAR(2)       NOT NULL,
    webhook_url            VARCHAR(2048) NOT NULL,
    description            VARCHAR(255),
    status                 VARCHAR(20)   NOT NULL CHECK (status IN (
        'CREATED', 'AWAITING_PAYMENT', 'DETECTED', 'CONFIRMED', 'SETTLED', 'EXPIRED', 'ON_HOLD', 'FAILED')),
    status_reason          VARCHAR(40),
    created_at             TIMESTAMPTZ   NOT NULL,
    expires_at             TIMESTAMPTZ   NOT NULL,
    version                BIGINT        NOT NULL,
    CONSTRAINT uq_payin_orders_merchant_order UNIQUE (merchant_id, merchant_order_id),
    CONSTRAINT ck_payin_orders_expiration CHECK (expires_at > created_at),
    CONSTRAINT ck_payin_orders_reason CHECK ((status IN ('ON_HOLD', 'FAILED')) = (status_reason IS NOT NULL))
);

CREATE INDEX ix_payin_orders_expiration ON payin_orders (expires_at) WHERE status IN ('CREATED', 'AWAITING_PAYMENT');

CREATE TABLE payin_order_metadata (
    payin_id UUID         NOT NULL REFERENCES payin_orders (id),
    key      VARCHAR(40)  NOT NULL,
    value    VARCHAR(255) NOT NULL,
    PRIMARY KEY (payin_id, key)
);

CREATE TABLE deposit_addresses (
    payin_id           UUID PRIMARY KEY REFERENCES payin_orders (id),
    network_code       VARCHAR(20)  NOT NULL REFERENCES networks (code),
    address            VARCHAR(128) NOT NULL,
    provider           VARCHAR(40)  NOT NULL,
    provider_reference VARCHAR(128) NOT NULL,
    CONSTRAINT uq_deposit_addresses_address UNIQUE (network_code, address)
);

-- La clave se reserva antes de insertar la orden, por eso la referencia se verifica al confirmar.
CREATE TABLE idempotency_keys (
    merchant_id     UUID         NOT NULL REFERENCES merchants (id),
    idempotency_key VARCHAR(128) NOT NULL,
    fingerprint     CHAR(64)     NOT NULL,
    payin_id        UUID         NOT NULL REFERENCES payin_orders (id) DEFERRABLE INITIALLY DEFERRED,
    created_at      TIMESTAMPTZ  NOT NULL,
    PRIMARY KEY (merchant_id, idempotency_key)
);
