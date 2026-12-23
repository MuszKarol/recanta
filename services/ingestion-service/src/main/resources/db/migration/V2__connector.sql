CREATE TABLE connector_source (
    id               VARCHAR(40)  PRIMARY KEY,
    tenant_id        VARCHAR(64)  NOT NULL,
    space_id         VARCHAR(40)  NOT NULL,
    name             VARCHAR(120) NOT NULL,
    connection       VARCHAR(64)  NOT NULL,
    kind             VARCHAR(16)  NOT NULL,
    scope            VARCHAR(512) NOT NULL,
    owner_id         VARCHAR(64)  NOT NULL,
    interval_minutes INTEGER      NOT NULL CHECK (interval_minutes > 0),
    enabled          BOOLEAN      NOT NULL,
    next_sync_at     TIMESTAMPTZ  NOT NULL,
    lease_until      TIMESTAMPTZ,
    last_run_at      TIMESTAMPTZ,
    last_status      VARCHAR(16),
    last_error       TEXT,
    created_at       TIMESTAMPTZ  NOT NULL
);
CREATE INDEX connector_source_due_idx ON connector_source (next_sync_at) WHERE enabled;
CREATE INDEX connector_source_tenant_idx ON connector_source (tenant_id, created_at);

CREATE TABLE connector_item (
    source_id   VARCHAR(40)   NOT NULL REFERENCES connector_source (id),
    external_id VARCHAR(1024) NOT NULL,
    tenant_id   VARCHAR(64)   NOT NULL,
    document_id VARCHAR(40),
    fingerprint VARCHAR(256)  NOT NULL,
    state       VARCHAR(16)   NOT NULL,
    note        TEXT,
    synced_at   TIMESTAMPTZ   NOT NULL,
    PRIMARY KEY (source_id, external_id)
);

CREATE TABLE connector_run (
    id          VARCHAR(40) PRIMARY KEY,
    source_id   VARCHAR(40) NOT NULL REFERENCES connector_source (id),
    tenant_id   VARCHAR(64) NOT NULL,
    started_at  TIMESTAMPTZ NOT NULL,
    finished_at TIMESTAMPTZ NOT NULL,
    status      VARCHAR(16) NOT NULL,
    created     INTEGER     NOT NULL,
    updated     INTEGER     NOT NULL,
    unchanged   INTEGER     NOT NULL,
    skipped     INTEGER     NOT NULL,
    removed     INTEGER     NOT NULL,
    failed      INTEGER     NOT NULL,
    truncated   BOOLEAN     NOT NULL,
    error       TEXT,
    failures    TEXT[]      NOT NULL
);
CREATE INDEX connector_run_source_idx ON connector_run (source_id, started_at DESC);
