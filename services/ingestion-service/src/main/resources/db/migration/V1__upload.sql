CREATE TABLE upload (
    version_id    VARCHAR(40)  PRIMARY KEY,
    tenant_id     VARCHAR(64)  NOT NULL,
    space_id      VARCHAR(40)  NOT NULL,
    document_id   VARCHAR(40)  NOT NULL,
    number        INTEGER      NOT NULL,
    title         VARCHAR(500) NOT NULL,
    filename      VARCHAR(255) NOT NULL,
    content_type  VARCHAR(120) NOT NULL,
    size_bytes    BIGINT       NOT NULL,
    sha256        CHAR(64)     NOT NULL,
    raw_uri       TEXT         NOT NULL,
    text_uri      TEXT,
    language      VARCHAR(8),
    status        VARCHAR(16)  NOT NULL,
    error         TEXT,
    uploaded_by   VARCHAR(64)  NOT NULL,
    uploaded_at   TIMESTAMPTZ  NOT NULL,
    UNIQUE (document_id, number)
);
CREATE INDEX upload_document_idx ON upload (tenant_id, document_id, number DESC);
