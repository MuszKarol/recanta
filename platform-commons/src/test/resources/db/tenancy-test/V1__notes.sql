CREATE TABLE note (
    tenant_id VARCHAR(64) NOT NULL,
    note_id   VARCHAR(40) NOT NULL,
    body      TEXT        NOT NULL,
    PRIMARY KEY (tenant_id, note_id)
);

CREATE TABLE note_tag (
    note_id VARCHAR(40) NOT NULL,
    tag     VARCHAR(40) NOT NULL
);
