-- Copies of state owned by grant-service, agent-registry-service, catalog-service and recall-service.
CREATE TABLE grant_copy (
    grant_id       VARCHAR(40)  PRIMARY KEY,
    tenant_id      VARCHAR(64)  NOT NULL,
    agent_id       VARCHAR(128) NOT NULL,
    space_ids      TEXT[]       NOT NULL,
    purposes       TEXT[]       NOT NULL,
    max_level      SMALLINT     NOT NULL,
    anonymization  VARCHAR(16)  NOT NULL,
    allowed_models TEXT[]       NOT NULL,
    max_chunks     INTEGER      NOT NULL,
    expires_at     TIMESTAMPTZ  NOT NULL,
    status         VARCHAR(16)  NOT NULL,
    status_reason  TEXT,
    updated_at     TIMESTAMPTZ  NOT NULL
);

CREATE INDEX grant_copy_agent_idx ON grant_copy (tenant_id, agent_id);

CREATE TABLE agent_state (
    tenant_id VARCHAR(64)  NOT NULL,
    agent_id  VARCHAR(128) NOT NULL,
    status    VARCHAR(16)  NOT NULL,
    version   BIGINT       NOT NULL,
    PRIMARY KEY (tenant_id, agent_id)
);

CREATE TABLE frozen_space (
    tenant_id VARCHAR(64) NOT NULL,
    space_id  VARCHAR(40) NOT NULL,
    reason    TEXT        NOT NULL,
    frozen_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (tenant_id, space_id)
);

CREATE TABLE published_document (
    tenant_id      VARCHAR(64) NOT NULL,
    document_id    VARCHAR(40) NOT NULL,
    space_id       VARCHAR(40) NOT NULL,
    version_id     VARCHAR(40) NOT NULL,
    classification SMALLINT    NOT NULL,
    published_at   TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (tenant_id, document_id)
);
