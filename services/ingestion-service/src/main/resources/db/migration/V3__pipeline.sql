CREATE TABLE pipeline_run (
    version_id    VARCHAR(40) PRIMARY KEY,
    tenant_id     VARCHAR(64) NOT NULL,
    document_id   VARCHAR(40) NOT NULL,
    state         VARCHAR(16) NOT NULL,
    stage         VARCHAR(16) NOT NULL,
    review_id     VARCHAR(64),
    started_at    TIMESTAMPTZ NOT NULL,
    updated_at    TIMESTAMPTZ NOT NULL,
    stalled_since TIMESTAMPTZ,
    finished_at   TIMESTAMPTZ
);
CREATE INDEX pipeline_run_state_idx ON pipeline_run (tenant_id, state, updated_at DESC);
CREATE UNIQUE INDEX pipeline_run_review_idx ON pipeline_run (review_id) WHERE review_id IS NOT NULL;

CREATE TABLE pipeline_step (
    version_id VARCHAR(40) NOT NULL REFERENCES pipeline_run (version_id),
    tenant_id  VARCHAR(64) NOT NULL,
    stage      VARCHAR(16) NOT NULL,
    reached_at TIMESTAMPTZ NOT NULL,
    detail     TEXT,
    PRIMARY KEY (version_id, stage)
);
