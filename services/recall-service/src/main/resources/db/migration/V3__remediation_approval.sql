-- Approved remediations, kept to correct notifications that are delivered after the approval.
CREATE TABLE remediation_approval (
    run_id      VARCHAR(40) PRIMARY KEY,
    tenant_id   VARCHAR(64) NOT NULL,
    recall_id   VARCHAR(40) NOT NULL REFERENCES recall (recall_id),
    answer_ids  TEXT[]      NOT NULL,
    approved_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX remediation_approval_recall ON remediation_approval (recall_id);
