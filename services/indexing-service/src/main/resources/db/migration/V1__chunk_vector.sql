CREATE EXTENSION IF NOT EXISTS vector;

-- Shared search index: columns mirror the Qdrant point payload so filters run on indexed columns.
CREATE TABLE chunk_vector (
    chunk_id        VARCHAR(64)  PRIMARY KEY,
    tenant_id       VARCHAR(64)  NOT NULL,
    space_id        VARCHAR(40)  NOT NULL,
    document_id     VARCHAR(40)  NOT NULL,
    version_id      VARCHAR(40)  NOT NULL,
    position        INTEGER      NOT NULL,
    classification  SMALLINT     NOT NULL CHECK (classification BETWEEN 0 AND 3),
    status          VARCHAR(16)  NOT NULL,
    anonymization   VARCHAR(16)  NOT NULL,
    embedding_model VARCHAR(64)  NOT NULL,
    lang            VARCHAR(8),
    title           VARCHAR(500) NOT NULL,
    content         TEXT         NOT NULL,
    token_count     INTEGER      NOT NULL,
    tsv             TSVECTOR     GENERATED ALWAYS AS (to_tsvector('simple', title || ' ' || content)) STORED,
    embedding       VECTOR(1024) NOT NULL,
    indexed_at      TIMESTAMPTZ  NOT NULL
);

CREATE INDEX chunk_vector_filter_idx ON chunk_vector (tenant_id, space_id, status, classification);
CREATE INDEX chunk_vector_version_idx ON chunk_vector (tenant_id, version_id);
CREATE INDEX chunk_vector_tsv_idx ON chunk_vector USING GIN (tsv);
CREATE INDEX chunk_vector_embedding_idx ON chunk_vector USING hnsw (embedding vector_cosine_ops);
