CREATE TABLE agent_grant (
    grant_id       VARCHAR(40)  PRIMARY KEY,
    tenant_id      VARCHAR(64)  NOT NULL,
    agent_id       VARCHAR(128) NOT NULL,
    space_ids      TEXT[]       NOT NULL,
    purposes       TEXT[]       NOT NULL,
    max_level      SMALLINT     NOT NULL CHECK (max_level BETWEEN 0 AND 3),
    anonymization  VARCHAR(16)  NOT NULL,
    allowed_models TEXT[]       NOT NULL,
    max_chunks     INTEGER      NOT NULL CHECK (max_chunks BETWEEN 1 AND 50),
    expires_at     TIMESTAMPTZ  NOT NULL,
    status         VARCHAR(16)  NOT NULL CHECK (status IN ('PENDING', 'ACTIVE', 'SUSPENDED', 'REVOKED', 'EXPIRED')),
    requested_by   VARCHAR(128) NOT NULL,
    approvals      TEXT[]       NOT NULL,
    status_reason  TEXT,
    renewal_of     VARCHAR(40)  REFERENCES agent_grant (grant_id),
    created_at     TIMESTAMPTZ  NOT NULL,
    updated_at     TIMESTAMPTZ  NOT NULL,
    CHECK (NOT (requested_by = ANY (approvals)))
);

CREATE INDEX agent_grant_agent_idx ON agent_grant (tenant_id, agent_id);
CREATE INDEX agent_grant_status_idx ON agent_grant (tenant_id, status, created_at);
CREATE INDEX agent_grant_open_expiry_idx ON agent_grant (expires_at) WHERE status IN ('PENDING', 'ACTIVE', 'SUSPENDED');

CREATE TABLE registered_agent (
    tenant_id  VARCHAR(64)  NOT NULL,
    agent_id   VARCHAR(128) NOT NULL,
    owner_id   VARCHAR(128) NOT NULL,
    purposes   TEXT[]       NOT NULL,
    status     VARCHAR(16)  NOT NULL,
    version    BIGINT       NOT NULL,
    PRIMARY KEY (tenant_id, agent_id)
);
