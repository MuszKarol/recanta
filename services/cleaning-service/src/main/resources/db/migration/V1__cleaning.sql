CREATE TABLE cleaned_version (
    tenant_id        VARCHAR(64)  NOT NULL,
    version_id       VARCHAR(40)  NOT NULL,
    document_id      VARCHAR(40)  NOT NULL,
    space_id         VARCHAR(40)  NOT NULL,
    clean_uri        TEXT         NOT NULL,
    sha256           CHAR(64)     NOT NULL,
    sim_hash         BIGINT,
    band0            INTEGER,
    band1            INTEGER,
    band2            INTEGER,
    band3            INTEGER,
    quality_score    SMALLINT     NOT NULL,
    issues           TEXT[]       NOT NULL,
    duplicate_of     VARCHAR(40),
    exact_duplicate  BOOLEAN      NOT NULL,
    cleaned_at       TIMESTAMPTZ  NOT NULL,
    PRIMARY KEY (tenant_id, version_id)
);
CREATE INDEX cleaned_version_sha_idx ON cleaned_version (tenant_id, sha256);
CREATE INDEX cleaned_version_band0_idx ON cleaned_version (tenant_id, band0) WHERE band0 IS NOT NULL;
CREATE INDEX cleaned_version_band1_idx ON cleaned_version (tenant_id, band1) WHERE band1 IS NOT NULL;
CREATE INDEX cleaned_version_band2_idx ON cleaned_version (tenant_id, band2) WHERE band2 IS NOT NULL;
CREATE INDEX cleaned_version_band3_idx ON cleaned_version (tenant_id, band3) WHERE band3 IS NOT NULL;
