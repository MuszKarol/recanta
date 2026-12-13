CREATE TABLE review_item (
    review_id          VARCHAR(40)  PRIMARY KEY,
    tenant_id          VARCHAR(64)  NOT NULL,
    kind               VARCHAR(24)  NOT NULL CHECK (kind IN ('DOCUMENT_VERSION', 'GRANT', 'RECALL', 'REMEDIATION')),
    subject_id         VARCHAR(128) NOT NULL,
    title              TEXT         NOT NULL,
    space_ids          TEXT[]       NOT NULL,
    submitted_by       VARCHAR(128) NOT NULL,
    required_approvals SMALLINT     NOT NULL CHECK (required_approvals >= 1),
    eligible_reviewers JSONB        NOT NULL,
    details            JSONB        NOT NULL,
    status             VARCHAR(16)  NOT NULL CHECK (status IN ('OPEN', 'APPROVED', 'REJECTED', 'WITHDRAWN')),
    approved_by        TEXT[]       NOT NULL,
    rejected_by        VARCHAR(128),
    requested_at       TIMESTAMPTZ  NOT NULL,
    due_at             TIMESTAMPTZ,
    overdue_at         TIMESTAMPTZ,
    updated_at         TIMESTAMPTZ  NOT NULL,
    UNIQUE (tenant_id, kind, subject_id)
);

CREATE INDEX review_item_queue_idx ON review_item (tenant_id, status, requested_at DESC);
CREATE INDEX review_item_due_idx ON review_item (due_at) WHERE status = 'OPEN' AND overdue_at IS NULL;

CREATE TABLE review_decision (
    review_id      VARCHAR(40)  NOT NULL REFERENCES review_item (review_id) ON DELETE CASCADE,
    seq            SMALLINT     NOT NULL,
    reviewer_id    VARCHAR(128) NOT NULL,
    approve        BOOLEAN      NOT NULL,
    comment        TEXT,
    classification SMALLINT CHECK (classification BETWEEN 0 AND 3),
    state          VARCHAR(16)  NOT NULL CHECK (state IN ('PENDING', 'ACCEPTED', 'REFUSED')),
    refused_reason TEXT,
    decided_at     TIMESTAMPTZ  NOT NULL,
    PRIMARY KEY (review_id, seq)
);
