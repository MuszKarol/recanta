CREATE TABLE pii_processing (
    version_id       VARCHAR(40) PRIMARY KEY,
    tenant_id        VARCHAR(64) NOT NULL,
    document_id      VARCHAR(40) NOT NULL,
    anonymized_uri   TEXT        NOT NULL,
    data_subjects    INTEGER     NOT NULL,
    suspicious_count INTEGER     NOT NULL,
    processed_at     TIMESTAMPTZ NOT NULL
);

CREATE TABLE pii_finding (
    id           BIGSERIAL PRIMARY KEY,
    tenant_id    VARCHAR(64) NOT NULL,
    version_id   VARCHAR(40) NOT NULL REFERENCES pii_processing (version_id),
    entity_type  VARCHAR(16) NOT NULL,
    start_offset INTEGER     NOT NULL,
    end_offset   INTEGER     NOT NULL,
    confidence   REAL        NOT NULL,
    action       VARCHAR(16) NOT NULL,
    token        VARCHAR(40) NOT NULL
);
CREATE INDEX pii_finding_token_idx ON pii_finding (tenant_id, token);
CREATE INDEX pii_finding_version_idx ON pii_finding (version_id);

CREATE TABLE suspicious_fragment (
    id           BIGSERIAL PRIMARY KEY,
    version_id   VARCHAR(40) NOT NULL REFERENCES pii_processing (version_id),
    start_offset INTEGER     NOT NULL,
    end_offset   INTEGER     NOT NULL,
    fragment     TEXT        NOT NULL
);

-- Kept apart from findings; ciphertext comes from OpenBao transit.
CREATE TABLE pseudonym (
    tenant_id   VARCHAR(64) NOT NULL,
    token       VARCHAR(40) NOT NULL,
    entity_type VARCHAR(16) NOT NULL,
    ciphertext  TEXT        NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (tenant_id, token)
);
