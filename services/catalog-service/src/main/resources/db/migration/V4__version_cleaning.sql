-- Quality and duplicates reported by cleaning-service, one row per version.
CREATE TABLE version_cleaning (
    version_id      VARCHAR(40) PRIMARY KEY REFERENCES document_version (id),
    tenant_id       VARCHAR(64) NOT NULL,
    quality_score   SMALLINT    NOT NULL,
    quality_issues  TEXT[]      NOT NULL,
    duplicate_of    VARCHAR(40),
    exact_duplicate BOOLEAN     NOT NULL,
    cleaned_at      TIMESTAMPTZ NOT NULL
);
