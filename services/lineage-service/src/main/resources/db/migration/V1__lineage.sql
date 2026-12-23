-- Dependency graph edges projected from integration events (ClickHouse holds the high-volume ones in phase 2).
CREATE TABLE version_chunk (
    tenant_id   VARCHAR(64)  NOT NULL,
    chunk_id    VARCHAR(128) NOT NULL,
    space_id    VARCHAR(40)  NOT NULL,
    document_id VARCHAR(40)  NOT NULL,
    version_id  VARCHAR(40)  NOT NULL,
    PRIMARY KEY (tenant_id, chunk_id)
);
CREATE INDEX version_chunk_version_idx ON version_chunk (tenant_id, version_id);
CREATE INDEX version_chunk_document_idx ON version_chunk (tenant_id, document_id);
CREATE INDEX version_chunk_space_idx ON version_chunk (tenant_id, space_id);

CREATE TABLE chunk_subject (
    tenant_id     VARCHAR(64)  NOT NULL,
    chunk_id      VARCHAR(128) NOT NULL,
    subject_token VARCHAR(128) NOT NULL,
    PRIMARY KEY (tenant_id, chunk_id, subject_token)
);

CREATE TABLE version_data_category (
    tenant_id  VARCHAR(64) NOT NULL,
    version_id VARCHAR(40) NOT NULL,
    category   VARCHAR(64) NOT NULL,
    PRIMARY KEY (tenant_id, version_id, category)
);

CREATE TABLE chunk_usage (
    tenant_id   VARCHAR(64)  NOT NULL,
    request_id  VARCHAR(40)  NOT NULL,
    chunk_id    VARCHAR(128) NOT NULL,
    agent_id    VARCHAR(128) NOT NULL,
    subject_id  VARCHAR(128) NOT NULL,
    occurred_at TIMESTAMPTZ  NOT NULL,
    PRIMARY KEY (tenant_id, request_id, chunk_id)
);
CREATE INDEX chunk_usage_chunk_idx ON chunk_usage (tenant_id, chunk_id, occurred_at);

CREATE TABLE answer_node (
    answer_id       VARCHAR(40)  PRIMARY KEY,
    tenant_id       VARCHAR(64)  NOT NULL,
    agent_id        VARCHAR(128) NOT NULL,
    subject_id      VARCHAR(128) NOT NULL,
    reported_at     TIMESTAMPTZ  NOT NULL,
    request_ids     TEXT[]       NOT NULL,
    cited_chunk_ids TEXT[]       NOT NULL,
    recipients      JSONB        NOT NULL,
    deliveries      JSONB        NOT NULL
);
CREATE INDEX answer_node_requests_idx ON answer_node USING GIN (request_ids);

CREATE TABLE answer_derivation (
    tenant_id   VARCHAR(64) NOT NULL,
    answer_id   VARCHAR(40) NOT NULL,
    space_id    VARCHAR(40) NOT NULL,
    document_id VARCHAR(40) NOT NULL,
    version_id  VARCHAR(40) NOT NULL,
    detected_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (tenant_id, answer_id, version_id)
);

-- Immutable dry-run snapshots.
CREATE TABLE impact_report (
    impact_id   VARCHAR(40)  PRIMARY KEY,
    tenant_id   VARCHAR(64)  NOT NULL,
    scope       JSONB        NOT NULL,
    targets     JSONB        NOT NULL,
    summary     JSONB        NOT NULL,
    computed_at TIMESTAMPTZ  NOT NULL,
    computed_by VARCHAR(128) NOT NULL,
    hash        CHAR(64)     NOT NULL
);

CREATE TABLE impact_exposure (
    impact_id   VARCHAR(40)   NOT NULL REFERENCES impact_report (impact_id),
    position    INT           NOT NULL,
    party_type  VARCHAR(20)   NOT NULL,
    party_id    VARCHAR(2000) NOT NULL,
    level       VARCHAR(16)   NOT NULL,
    level_rank  SMALLINT      NOT NULL,
    answer_ids  TEXT[]        NOT NULL,
    agent_ids   TEXT[]        NOT NULL,
    requests    INT           NOT NULL,
    first_at    TIMESTAMPTZ   NOT NULL,
    last_at     TIMESTAMPTZ   NOT NULL,
    PRIMARY KEY (impact_id, position)
);
CREATE INDEX impact_exposure_level_idx ON impact_exposure (impact_id, level_rank);

CREATE OR REPLACE RULE impact_report_no_update AS ON UPDATE TO impact_report DO INSTEAD NOTHING;
CREATE OR REPLACE RULE impact_report_no_delete AS ON DELETE TO impact_report DO INSTEAD NOTHING;
CREATE OR REPLACE RULE impact_exposure_no_update AS ON UPDATE TO impact_exposure DO INSTEAD NOTHING;
