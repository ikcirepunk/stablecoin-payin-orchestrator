CREATE TABLE networks (
    code                   VARCHAR(20) PRIMARY KEY,
    name                   VARCHAR(60) NOT NULL,
    address_format         VARCHAR(20) NOT NULL CHECK (address_format IN ('EVM', 'STELLAR')),
    required_confirmations INTEGER     NOT NULL CHECK (required_confirmations >= 1)
);

CREATE TABLE assets (
    code VARCHAR(12) PRIMARY KEY,
    name VARCHAR(60) NOT NULL
);

-- Los decimales pertenecen a la combinación de activo y red: USDC usa 6 en Ethereum y 7 en Stellar.
CREATE TABLE asset_networks (
    id             INTEGER PRIMARY KEY,
    asset_code     VARCHAR(12)  NOT NULL REFERENCES assets (code),
    network_code   VARCHAR(20)  NOT NULL REFERENCES networks (code),
    token_contract VARCHAR(128) NOT NULL,
    decimals       INTEGER      NOT NULL CHECK (decimals BETWEEN 0 AND 30),
    enabled        BOOLEAN      NOT NULL DEFAULT TRUE,
    CONSTRAINT uq_asset_networks UNIQUE (asset_code, network_code),
    CONSTRAINT uq_asset_networks_contract UNIQUE (network_code, token_contract)
);

CREATE TABLE merchants (
    id           UUID PRIMARY KEY,
    name         VARCHAR(150) NOT NULL,
    api_key_hash CHAR(64)     NOT NULL,
    active       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_merchants_api_key UNIQUE (api_key_hash)
);

CREATE TABLE payers (
    id              UUID PRIMARY KEY,
    merchant_id     UUID         NOT NULL REFERENCES merchants (id),
    document_type   VARCHAR(10)  NOT NULL,
    document_number VARCHAR(30)  NOT NULL,
    full_name       VARCHAR(150) NOT NULL,
    email           VARCHAR(254) NOT NULL,
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_payers_document UNIQUE (merchant_id, document_type, document_number)
);

INSERT INTO networks (code, name, address_format, required_confirmations) VALUES
    ('ETHEREUM', 'Ethereum', 'EVM', 64),
    ('POLYGON', 'Polygon PoS', 'EVM', 128),
    ('STELLAR', 'Stellar', 'STELLAR', 1);

INSERT INTO assets (code, name) VALUES
    ('USDC', 'USD Coin'),
    ('USDT', 'Tether USD');

-- Contratos públicos de los emisores. USDT no se emite en Stellar.
INSERT INTO asset_networks (id, asset_code, network_code, token_contract, decimals) VALUES
    (1, 'USDC', 'ETHEREUM', '0xa0b86991c6218b36c1d19d4a2e9eb0ce3606eb48', 6),
    (2, 'USDT', 'ETHEREUM', '0xdac17f958d2ee523a2206206994597c13d831ec7', 6),
    (3, 'USDC', 'POLYGON', '0x3c499c542cef5e3811e1192ce70d8cc03d5c3359', 6),
    (4, 'USDT', 'POLYGON', '0xc2132d05d31c914a87c6611c10748aeb04b58e8f', 6),
    (5, 'USDC', 'STELLAR', 'GA5ZSEJYB37JRC5AVCIA5MOP4RHTM335X2KGX3IHOJAPP5RE34K4KZVN', 7);
