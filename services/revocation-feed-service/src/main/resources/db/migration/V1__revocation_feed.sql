CREATE TABLE agent_endpoint (
    tenant_id   TEXT    NOT NULL,
    agent_id    TEXT    NOT NULL,
    webhook_url TEXT,
    active      BOOLEAN NOT NULL,
    version     BIGINT  NOT NULL,
    PRIMARY KEY (tenant_id, agent_id)
);

CREATE TABLE webhook_delivery (
    delivery_id      TEXT        PRIMARY KEY,
    tenant_id        TEXT        NOT NULL,
    revocation_id    TEXT        NOT NULL,
    agent_id         TEXT        NOT NULL,
    url              TEXT        NOT NULL,
    payload          TEXT        NOT NULL,
    status           TEXT        NOT NULL CHECK (status IN ('PENDING', 'DELIVERED', 'FAILED', 'ACKED')),
    attempts         INT         NOT NULL,
    next_attempt_at  TIMESTAMPTZ NOT NULL,
    lease_until      TIMESTAMPTZ,
    last_error       TEXT,
    last_status_code INT,
    created_at       TIMESTAMPTZ NOT NULL,
    completed_at     TIMESTAMPTZ,
    UNIQUE (tenant_id, revocation_id, agent_id)
);

CREATE INDEX webhook_delivery_due_idx ON webhook_delivery (next_attempt_at) WHERE status = 'PENDING';
CREATE INDEX webhook_delivery_agent_idx ON webhook_delivery (tenant_id, agent_id, created_at DESC);

CREATE TABLE webhook_secret (
    tenant_id  TEXT        NOT NULL,
    agent_id   TEXT        NOT NULL,
    sealed     BYTEA       NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ,
    PRIMARY KEY (tenant_id, agent_id, created_at)
);
