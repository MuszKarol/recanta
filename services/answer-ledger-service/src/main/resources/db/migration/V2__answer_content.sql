-- Question and answer text, only for tenants that enabled content storage. Encrypted with a key of the tenant.
CREATE TABLE answer_content (
    answer_id   VARCHAR(40)  PRIMARY KEY REFERENCES answer (answer_id),
    tenant_id   VARCHAR(64)  NOT NULL,
    question_ct TEXT,
    answer_ct   TEXT         NOT NULL,
    stored_at   TIMESTAMPTZ  NOT NULL,
    expires_at  TIMESTAMPTZ  NOT NULL
);

CREATE INDEX answer_content_expires_idx ON answer_content (expires_at);
