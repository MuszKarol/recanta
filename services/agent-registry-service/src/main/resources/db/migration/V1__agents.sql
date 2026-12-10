CREATE TABLE agent (
    tenant_id   TEXT        NOT NULL,
    agent_id    TEXT        NOT NULL,
    name        TEXT        NOT NULL,
    owner_id    TEXT        NOT NULL,
    purposes    TEXT[]      NOT NULL DEFAULT '{}',
    status      TEXT        NOT NULL CHECK (status IN ('ACTIVE', 'SUSPENDED', 'RETIRED')),
    webhook_url TEXT,
    version     BIGINT      NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL,
    updated_at  TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (tenant_id, agent_id)
);

CREATE INDEX agent_owner_idx ON agent (tenant_id, owner_id);
