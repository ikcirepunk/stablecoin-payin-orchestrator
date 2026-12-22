CREATE TABLE outbox_messages (
    id              UUID PRIMARY KEY,
    payin_id        UUID        NOT NULL REFERENCES payin_orders (id),
    event_type      VARCHAR(60) NOT NULL,
    payload         JSONB       NOT NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'DELIVERED', 'FAILED')),
    attempts        INTEGER     NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_error      VARCHAR(500),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    delivered_at    TIMESTAMPTZ
);

CREATE INDEX ix_outbox_messages_pending ON outbox_messages (next_attempt_at) WHERE status = 'PENDING';
