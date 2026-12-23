CREATE TABLE notification_template (
    template_id  VARCHAR(40)  PRIMARY KEY,
    tenant_id    VARCHAR(64)  NOT NULL,
    recall_type  VARCHAR(16)  NOT NULL,
    version      INT          NOT NULL,
    subject      VARCHAR(200) NOT NULL,
    body         TEXT         NOT NULL,
    status       VARCHAR(16)  NOT NULL CHECK (status IN ('DRAFT', 'APPROVED', 'RETIRED')),
    author_id    VARCHAR(128) NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL,
    approver_id  VARCHAR(128),
    approved_at  TIMESTAMPTZ,
    UNIQUE (tenant_id, recall_type, version),
    CHECK (status = 'DRAFT' OR approver_id IS NOT NULL),
    CHECK (approver_id IS NULL OR approver_id <> author_id)
);

-- At most one approved text per recall type and tenant.
CREATE UNIQUE INDEX notification_template_approved_idx
    ON notification_template (tenant_id, recall_type) WHERE status = 'APPROVED';

CREATE TABLE notification_dispatch (
    dispatch_id      VARCHAR(40)  PRIMARY KEY,
    tenant_id        VARCHAR(64)  NOT NULL,
    notification_id  VARCHAR(40)  NOT NULL,
    recall_id        VARCHAR(40)  NOT NULL,
    recipient_id     VARCHAR(128) NOT NULL,
    kind             VARCHAR(16)  NOT NULL CHECK (kind IN ('INITIAL', 'REMINDER')),
    recall_type      VARCHAR(16)  NOT NULL,
    severity         VARCHAR(16)  NOT NULL,
    template_values  JSONB        NOT NULL,
    status           VARCHAR(16)  NOT NULL CHECK (status IN ('PENDING', 'SENT', 'FAILED', 'SKIPPED')),
    channel          VARCHAR(16),
    attempts         INT          NOT NULL,
    next_attempt_at  TIMESTAMPTZ  NOT NULL,
    lease_until      TIMESTAMPTZ,
    last_error       TEXT,
    created_at       TIMESTAMPTZ  NOT NULL,
    completed_at     TIMESTAMPTZ,
    UNIQUE (notification_id, kind)
);

CREATE INDEX notification_dispatch_due_idx ON notification_dispatch (next_attempt_at) WHERE status = 'PENDING';
CREATE INDEX notification_dispatch_recall_idx ON notification_dispatch (tenant_id, recall_id);

CREATE TABLE notification_read (
    notification_id VARCHAR(40) PRIMARY KEY,
    tenant_id       VARCHAR(64) NOT NULL,
    read_at         TIMESTAMPTZ NOT NULL
);
