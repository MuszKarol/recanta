-- Audit log: human and system actions from every service, chained per tenant (OpenSearch index in phase 3).
CREATE TABLE audit_entry (
    tenant_id     VARCHAR(64)  NOT NULL,
    seq           BIGINT       NOT NULL,
    event_id      VARCHAR(64)  NOT NULL,
    occurred_at   TIMESTAMPTZ  NOT NULL,
    recorded_at   TIMESTAMPTZ  NOT NULL,
    service       VARCHAR(64)  NOT NULL,
    actor_type    VARCHAR(16)  NOT NULL,
    actor_id      VARCHAR(128) NOT NULL,
    action        VARCHAR(96)  NOT NULL,
    resource_type VARCHAR(64)  NOT NULL,
    resource_id   VARCHAR(200) NOT NULL,
    decision      VARCHAR(32),
    trace_id      VARCHAR(64),
    attributes    JSONB        NOT NULL,
    prev_hash     CHAR(64)     NOT NULL,
    hash          CHAR(64)     NOT NULL,
    PRIMARY KEY (tenant_id, seq)
);

CREATE UNIQUE INDEX audit_entry_event_idx ON audit_entry (tenant_id, event_id);
CREATE INDEX audit_entry_actor_idx ON audit_entry (tenant_id, actor_id, seq);
CREATE INDEX audit_entry_resource_idx ON audit_entry (tenant_id, resource_type, resource_id, seq);
CREATE INDEX audit_entry_action_idx ON audit_entry (tenant_id, action text_pattern_ops, seq);
CREATE INDEX audit_entry_time_idx ON audit_entry USING BRIN (occurred_at);

CREATE TABLE audit_chain_head (
    tenant_id  VARCHAR(64) PRIMARY KEY,
    last_seq   BIGINT      NOT NULL,
    last_hash  CHAR(64)    NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

-- One row per batch written to the WORM bucket.
CREATE TABLE audit_anchor (
    tenant_id    VARCHAR(64) NOT NULL,
    first_seq    BIGINT      NOT NULL,
    last_seq     BIGINT      NOT NULL,
    last_hash    CHAR(64)    NOT NULL,
    batch_sha256 CHAR(64)    NOT NULL,
    object_uri   TEXT        NOT NULL,
    anchored_at  TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (tenant_id, last_seq)
);

-- Rows of the log are never changed or removed, also not by hand.
CREATE FUNCTION audit_entry_immutable() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'audit_entry rows cannot be changed or removed';
END;
$$;

CREATE TRIGGER audit_entry_no_update BEFORE UPDATE OR DELETE ON audit_entry
    FOR EACH ROW EXECUTE FUNCTION audit_entry_immutable();
