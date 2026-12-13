CREATE TABLE extraction (
    tenant_id    VARCHAR(64)  NOT NULL,
    version_id   VARCHAR(40)  NOT NULL,
    document_id  VARCHAR(40)  NOT NULL,
    space_id     VARCHAR(40)  NOT NULL,
    status       VARCHAR(16)  NOT NULL,
    text_uri     TEXT,
    language     VARCHAR(8),
    characters   INTEGER      NOT NULL,
    ocr          BOOLEAN      NOT NULL,
    pages        INTEGER,
    tables       INTEGER      NOT NULL,
    failure      VARCHAR(32),
    finished_at  TIMESTAMPTZ  NOT NULL,
    PRIMARY KEY (tenant_id, version_id)
);
CREATE INDEX extraction_failed_idx ON extraction (finished_at DESC) WHERE status = 'FAILED';
