CREATE TABLE version_artifact (
    tenant_id  VARCHAR(64) NOT NULL,
    version_id VARCHAR(40) NOT NULL REFERENCES document_version (id),
    type       VARCHAR(16) NOT NULL,
    uri        TEXT        NOT NULL,
    PRIMARY KEY (version_id, type)
);
