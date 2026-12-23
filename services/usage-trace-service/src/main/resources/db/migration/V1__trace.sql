-- Usage trace: one row per retrieved or cited chunk, chained per tenant (ClickHouse knowledge_usage in phase 2).
CREATE TABLE knowledge_usage (
    tenant_id      VARCHAR(64)  NOT NULL,
    seq            BIGINT       NOT NULL,
    event_id       VARCHAR(64)  NOT NULL,
    occurred_at    TIMESTAMPTZ  NOT NULL,
    type           VARCHAR(16)  NOT NULL,
    request_id     VARCHAR(40)  NOT NULL,
    trace_id       VARCHAR(64),
    subject_id     VARCHAR(128) NOT NULL,
    actor_id       VARCHAR(128),
    client_id      VARCHAR(128),
    purpose        VARCHAR(64),
    channel        VARCHAR(8)   NOT NULL,
    tool_name      VARCHAR(40)  NOT NULL,
    grant_id       VARCHAR(200),
    query_hash     CHAR(64)     NOT NULL,
    space_id       VARCHAR(40),
    document_id    VARCHAR(40),
    version_id     VARCHAR(40),
    chunk_id       VARCHAR(64),
    classification SMALLINT,
    rank           INTEGER,
    score          REAL,
    denial_reason  VARCHAR(32),
    prev_hash      CHAR(64)     NOT NULL,
    hash           CHAR(64)     NOT NULL,
    PRIMARY KEY (tenant_id, seq)
);

CREATE UNIQUE INDEX knowledge_usage_event_idx ON knowledge_usage (tenant_id, event_id, type, COALESCE(chunk_id, ''));
CREATE INDEX knowledge_usage_document_idx ON knowledge_usage (tenant_id, document_id, occurred_at);
CREATE INDEX knowledge_usage_subject_idx ON knowledge_usage (tenant_id, subject_id, occurred_at);
CREATE INDEX knowledge_usage_request_idx ON knowledge_usage (tenant_id, request_id);
CREATE INDEX knowledge_usage_time_idx ON knowledge_usage USING BRIN (occurred_at);

CREATE TABLE trace_chain_head (
    tenant_id  VARCHAR(64) PRIMARY KEY,
    last_seq   BIGINT      NOT NULL,
    last_hash  CHAR(64)    NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);
