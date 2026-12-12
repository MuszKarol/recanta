-- One remediation per recall. Question and answer texts are encrypted per tenant.
CREATE TABLE remediation_run (
    run_id                  VARCHAR(40)  PRIMARY KEY,
    tenant_id               VARCHAR(64)  NOT NULL,
    recall_id               VARCHAR(40)  NOT NULL,
    status                  VARCHAR(24)  NOT NULL CHECK (status IN ('QUEUED', 'PROPOSED', 'NOTHING_TO_CORRECT',
                                'APPROVED', 'REJECTED', 'SKIPPED', 'FAILED')),
    replacement_version_id  VARCHAR(40),
    space_ids               TEXT[]       NOT NULL,
    answers                 INTEGER      NOT NULL,
    changed                 INTEGER      NOT NULL,
    truncated               BOOLEAN      NOT NULL,
    attempts                INTEGER      NOT NULL,
    next_attempt_at         TIMESTAMPTZ  NOT NULL,
    lease_until             TIMESTAMPTZ,
    last_error              TEXT,
    decided_by              VARCHAR(128),
    created_at              TIMESTAMPTZ  NOT NULL,
    proposed_at             TIMESTAMPTZ,
    decided_at              TIMESTAMPTZ,
    UNIQUE (tenant_id, recall_id)
);
CREATE INDEX remediation_run_due_idx ON remediation_run (next_attempt_at) WHERE status = 'QUEUED';

CREATE TABLE remediation_item (
    run_id        VARCHAR(40)  NOT NULL REFERENCES remediation_run (run_id),
    answer_id     VARCHAR(40)  NOT NULL,
    tenant_id     VARCHAR(64)  NOT NULL,
    outcome       VARCHAR(16)  NOT NULL CHECK (outcome IN ('UNCHANGED', 'CHANGED', 'NO_REPLACEMENT', 'NO_CONTENT',
                      'DENIED', 'FAILED')),
    note          TEXT,
    question_ct   TEXT,
    original_ct   TEXT,
    corrected_ct  TEXT,
    excluded      BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at    TIMESTAMPTZ  NOT NULL,
    PRIMARY KEY (run_id, answer_id)
);
