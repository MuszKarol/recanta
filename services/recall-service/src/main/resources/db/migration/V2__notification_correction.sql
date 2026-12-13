-- One correction per notification: a recall has at most one approved remediation.
CREATE TABLE notification_correction (
    notification_id VARCHAR(40) PRIMARY KEY REFERENCES notification (notification_id),
    tenant_id       VARCHAR(64) NOT NULL,
    run_id          VARCHAR(40) NOT NULL,
    answer_ids      TEXT[]      NOT NULL,
    sent_at         TIMESTAMPTZ NOT NULL
);
