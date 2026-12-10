CREATE TABLE breach_report (
    report_id       TEXT PRIMARY KEY,
    tenant_id       TEXT NOT NULL,
    recall_id       TEXT NOT NULL,
    status          TEXT NOT NULL CHECK (status IN ('PENDING', 'NOT_APPLICABLE', 'DRAFT', 'DECIDED')),
    awareness_at    TIMESTAMPTZ,
    deadline        TIMESTAMPTZ,
    version         INT NOT NULL DEFAULT 0,
    risk            TEXT CHECK (risk IN ('NONE', 'RISK', 'HIGH')),
    decision        TEXT CHECK (decision IN ('NOTIFY', 'NO_NOTIFICATION')),
    justification   TEXT,
    decided_by      TEXT,
    decided_at      TIMESTAMPTZ,
    late            BOOLEAN,
    note            TEXT,
    attempts        INT NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL,
    updated_at      TIMESTAMPTZ NOT NULL,
    UNIQUE (tenant_id, recall_id),
    CHECK ((status = 'DECIDED') = (decision IS NOT NULL)),
    CHECK (status <> 'PENDING' OR next_attempt_at IS NOT NULL)
);

CREATE INDEX breach_report_due ON breach_report (next_attempt_at) WHERE status = 'PENDING';
CREATE INDEX breach_report_tenant ON breach_report (tenant_id, created_at DESC);

-- Versions are evidence: never updated, only added.
CREATE TABLE breach_report_version (
    report_id  TEXT NOT NULL REFERENCES breach_report (report_id),
    version    INT NOT NULL CHECK (version > 0),
    facts      JSONB NOT NULL,
    assessment JSONB,
    hash       TEXT NOT NULL,
    created_by TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (report_id, version)
);

CREATE TABLE breach_export (
    export_id  TEXT PRIMARY KEY,
    tenant_id  TEXT NOT NULL,
    report_id  TEXT NOT NULL REFERENCES breach_report (report_id),
    version    INT NOT NULL,
    format     TEXT NOT NULL CHECK (format IN ('DOCX', 'PDF', 'EVIDENCE')),
    uri        TEXT NOT NULL,
    sha256     TEXT NOT NULL,
    size_bytes BIGINT NOT NULL,
    created_by TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    FOREIGN KEY (report_id, version) REFERENCES breach_report_version (report_id, version)
);

CREATE INDEX breach_export_report ON breach_export (report_id, created_at);

CREATE TABLE recall_timeline (
    event_id      TEXT PRIMARY KEY,
    tenant_id     TEXT NOT NULL,
    recall_id     TEXT,
    revocation_id TEXT,
    kind          TEXT NOT NULL,
    at            TIMESTAMPTZ NOT NULL,
    actor_id      TEXT NOT NULL,
    details       JSONB NOT NULL,
    CHECK (recall_id IS NOT NULL OR revocation_id IS NOT NULL)
);

CREATE INDEX recall_timeline_recall ON recall_timeline (tenant_id, recall_id, at);
CREATE INDEX recall_timeline_revocation ON recall_timeline (tenant_id, revocation_id) WHERE revocation_id IS NOT NULL;
