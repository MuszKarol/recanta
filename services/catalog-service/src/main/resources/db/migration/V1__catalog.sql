CREATE TABLE knowledge_space (
    id                     VARCHAR(40)  PRIMARY KEY,
    tenant_id              VARCHAR(64)  NOT NULL,
    name                   VARCHAR(200) NOT NULL,
    owner_id               VARCHAR(64)  NOT NULL,
    default_classification SMALLINT     NOT NULL CHECK (default_classification BETWEEN 0 AND 3),
    anonymization_profile  VARCHAR(64)  NOT NULL,
    chunking_strategy      VARCHAR(64)  NOT NULL,
    embedding_model        VARCHAR(64)  NOT NULL,
    retention_days         INTEGER      NOT NULL,
    review_required        BOOLEAN      NOT NULL,
    auto_approve_max       SMALLINT     NOT NULL,
    frozen                 BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at             TIMESTAMPTZ  NOT NULL,
    UNIQUE (tenant_id, name)
);

CREATE TABLE document (
    id                VARCHAR(40)  PRIMARY KEY,
    tenant_id         VARCHAR(64)  NOT NULL,
    space_id          VARCHAR(40)  NOT NULL REFERENCES knowledge_space (id),
    title             VARCHAR(500) NOT NULL,
    source            TEXT         NOT NULL,
    tags              TEXT[]       NOT NULL DEFAULT '{}',
    active_version_id VARCHAR(40),
    created_at        TIMESTAMPTZ  NOT NULL
);
CREATE INDEX document_space_idx ON document (tenant_id, space_id, created_at DESC);

CREATE TABLE document_version (
    id                     VARCHAR(40) PRIMARY KEY,
    tenant_id              VARCHAR(64) NOT NULL,
    document_id            VARCHAR(40) NOT NULL REFERENCES document (id),
    number                 INTEGER     NOT NULL,
    sha256                 CHAR(64)    NOT NULL,
    status                 VARCHAR(20) NOT NULL,
    classification         SMALLINT    NOT NULL CHECK (classification BETWEEN 0 AND 3),
    created_by             VARCHAR(64) NOT NULL,
    created_at             TIMESTAMPTZ NOT NULL,
    updated_at             TIMESTAMPTZ NOT NULL,
    recall_id              VARCHAR(40),
    replacement_version_id VARCHAR(40),
    UNIQUE (document_id, number)
);
CREATE INDEX document_version_doc_idx ON document_version (tenant_id, document_id);

CREATE TABLE review_task (
    id                 VARCHAR(40) PRIMARY KEY,
    tenant_id          VARCHAR(64) NOT NULL,
    space_id           VARCHAR(40) NOT NULL,
    document_id        VARCHAR(40) NOT NULL,
    version_id         VARCHAR(40) NOT NULL REFERENCES document_version (id),
    submitted_by       VARCHAR(64) NOT NULL,
    required_approvals SMALLINT    NOT NULL,
    status             VARCHAR(16) NOT NULL,
    decisions          JSONB       NOT NULL DEFAULT '[]',
    created_at         TIMESTAMPTZ NOT NULL,
    due_at             TIMESTAMPTZ NOT NULL
);
CREATE INDEX review_task_open_idx ON review_task (tenant_id, space_id) WHERE status = 'OPEN';

