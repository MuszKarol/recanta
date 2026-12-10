-- Agent grants (grant-service takes these over in phase 2).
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
    status         VARCHAR(16)  NOT NULL,
    requested_by   VARCHAR(128) NOT NULL,
    approvals      TEXT[]       NOT NULL,
    status_reason  TEXT,
    created_at     TIMESTAMPTZ  NOT NULL,
    updated_at     TIMESTAMPTZ  NOT NULL
);

CREATE INDEX agent_grant_agent_idx ON agent_grant (tenant_id, agent_id);

-- Kill switch state, checked on every request.
CREATE TABLE frozen_space (
    tenant_id VARCHAR(64) NOT NULL,
    space_id  VARCHAR(40) NOT NULL,
    reason    TEXT        NOT NULL,
    frozen_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (tenant_id, space_id)
);

CREATE TABLE recalled_item (
    tenant_id   VARCHAR(64) NOT NULL,
    item_id     VARCHAR(64) NOT NULL,
    recall_id   VARCHAR(40) NOT NULL,
    recalled_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (tenant_id, item_id)
);
