CREATE TABLE version_text (
    tenant_id    VARCHAR(64) NOT NULL,
    version_id   VARCHAR(40) NOT NULL,
    document_id  VARCHAR(40) NOT NULL,
    text_uri     TEXT        NOT NULL,
    PRIMARY KEY (tenant_id, version_id)
);

CREATE TABLE change_review (
    tenant_id            VARCHAR(64)  NOT NULL,
    version_id           VARCHAR(40)  NOT NULL,
    previous_version_id  VARCHAR(40)  NOT NULL,
    document_id          VARCHAR(40)  NOT NULL,
    changes              INTEGER      NOT NULL,
    reasons              TEXT[]       NOT NULL,
    justification        TEXT         NOT NULL,
    outcome              VARCHAR(16)  NOT NULL,
    recall_id            VARCHAR(40),
    impact_id            VARCHAR(40),
    reviewed_at          TIMESTAMPTZ  NOT NULL,
    decided_at           TIMESTAMPTZ,
    PRIMARY KEY (tenant_id, version_id)
);
CREATE UNIQUE INDEX change_review_recall_idx ON change_review (tenant_id, recall_id) WHERE recall_id IS NOT NULL;
CREATE INDEX change_review_recent_idx ON change_review (tenant_id, reviewed_at DESC);
