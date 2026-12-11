-- Answer ledger: what came out of retrieved knowledge and who received it.
CREATE TABLE answer (
    answer_id                  VARCHAR(40)  PRIMARY KEY,
    tenant_id                  VARCHAR(64)  NOT NULL,
    subject_id                 VARCHAR(128) NOT NULL,
    agent_id                   VARCHAR(128) NOT NULL,
    answer_hash                CHAR(64)     NOT NULL,
    request_ids                TEXT[]       NOT NULL,
    cited_chunk_ids            TEXT[]       NOT NULL,
    citation_outside_retrieval BOOLEAN      NOT NULL,
    receipt                    TEXT         NOT NULL,
    reported_at                TIMESTAMPTZ  NOT NULL
);

CREATE UNIQUE INDEX answer_dedupe_idx ON answer (tenant_id, agent_id, answer_hash);

CREATE TABLE answer_recipient (
    answer_id  VARCHAR(40)  NOT NULL REFERENCES answer (answer_id),
    subject_id VARCHAR(256) NOT NULL,
    type       VARCHAR(16)  NOT NULL,
    PRIMARY KEY (answer_id, subject_id, type)
);

CREATE TABLE answer_delivery (
    id           BIGSERIAL    PRIMARY KEY,
    answer_id    VARCHAR(40)  NOT NULL REFERENCES answer (answer_id),
    channel      VARCHAR(16)  NOT NULL,
    target       VARCHAR(2000) NOT NULL,
    recipient_id VARCHAR(256) NOT NULL,
    delivered_at TIMESTAMPTZ  NOT NULL
);

CREATE INDEX answer_delivery_answer_idx ON answer_delivery (answer_id);

-- Retrievals from knowledge.usage that an answer report may cite; chunk_id is empty for a request without chunks.
CREATE TABLE retrieval (
    tenant_id    VARCHAR(64)  NOT NULL,
    request_id   VARCHAR(64)  NOT NULL,
    chunk_id     VARCHAR(128) NOT NULL,
    subject_id   VARCHAR(128) NOT NULL,
    agent_id     VARCHAR(128) NOT NULL,
    retrieved_at TIMESTAMPTZ  NOT NULL,
    PRIMARY KEY (tenant_id, request_id, chunk_id)
);

CREATE INDEX retrieval_retrieved_at_idx ON retrieval (retrieved_at);
