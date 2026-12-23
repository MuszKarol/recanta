CREATE TABLE recall (
    recall_id                 VARCHAR(40)  PRIMARY KEY,
    tenant_id                 VARCHAR(64)  NOT NULL,
    recall_type               VARCHAR(16)  NOT NULL,
    severity                  VARCHAR(16)  NOT NULL,
    reason                    TEXT         NOT NULL,
    scope                     JSONB        NOT NULL,
    replacement_version_id    VARCHAR(40),
    opened_by                 VARCHAR(128) NOT NULL,
    opened_at                 TIMESTAMPTZ  NOT NULL,
    awareness_at              TIMESTAMPTZ  NOT NULL,
    status                    VARCHAR(16)  NOT NULL,
    impact_id                 VARCHAR(40),
    impact_hash               VARCHAR(64),
    space_ids                 TEXT[]       NOT NULL,
    approvals                 JSONB        NOT NULL,
    notifications_approved_by VARCHAR(128),
    closed_by                 VARCHAR(128),
    close_reason              TEXT,
    updated_at                TIMESTAMPTZ  NOT NULL
);

CREATE INDEX recall_tenant_idx ON recall (tenant_id, opened_at DESC);

-- Agent revocation list. Ids are time ordered, so agents page through it with an id cursor.
CREATE TABLE revocation (
    revocation_id          VARCHAR(40)  PRIMARY KEY,
    tenant_id              VARCHAR(64)  NOT NULL,
    recall_id              VARCHAR(40)  NOT NULL REFERENCES recall (recall_id),
    agent_id               VARCHAR(128) NOT NULL,
    recall_type            VARCHAR(16)  NOT NULL,
    severity               VARCHAR(16)  NOT NULL,
    document_id            VARCHAR(40)  NOT NULL,
    version_ids            TEXT[]       NOT NULL,
    chunk_ids              TEXT[]       NOT NULL,
    replacement_version_id VARCHAR(40),
    issued_at              TIMESTAMPTZ  NOT NULL,
    ack_deadline           TIMESTAMPTZ  NOT NULL,
    status                 VARCHAR(16)  NOT NULL,
    acked_at               TIMESTAMPTZ,
    removed_count          INTEGER,
    UNIQUE (recall_id, agent_id, document_id)
);

CREATE INDEX revocation_agent_idx ON revocation (tenant_id, agent_id, revocation_id);
CREATE INDEX revocation_recall_idx ON revocation (recall_id);

CREATE TABLE notification (
    notification_id VARCHAR(40)  PRIMARY KEY,
    tenant_id       VARCHAR(64)  NOT NULL,
    recall_id       VARCHAR(40)  NOT NULL REFERENCES recall (recall_id),
    recipient_id    VARCHAR(128) NOT NULL,
    recipient_type  VARCHAR(16)  NOT NULL,
    exposure_level  VARCHAR(16)  NOT NULL,
    answer_ids      TEXT[]       NOT NULL,
    channel         VARCHAR(16)  NOT NULL,
    address         VARCHAR(320),
    status          VARCHAR(16)  NOT NULL,
    sent_at         TIMESTAMPTZ,
    read_at         TIMESTAMPTZ,
    reminded_at     TIMESTAMPTZ,
    UNIQUE (recall_id, recipient_id)
);

CREATE INDEX notification_recall_idx ON notification (recall_id);
