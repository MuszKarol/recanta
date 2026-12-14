-- The steward agent's second PII pass and metadata suggestions, one row per version.
CREATE TABLE version_screening (
    version_id               VARCHAR(40) PRIMARY KEY REFERENCES document_version (id),
    tenant_id                VARCHAR(64) NOT NULL,
    screened                 BOOLEAN     NOT NULL,
    note                     TEXT,
    residual_types           TEXT[]      NOT NULL,
    residual_counts          INT[]       NOT NULL,
    summary                  TEXT,
    keywords                 TEXT[]      NOT NULL,
    language                 VARCHAR(8),
    suggested_classification SMALLINT,
    screened_at              TIMESTAMPTZ NOT NULL
);
