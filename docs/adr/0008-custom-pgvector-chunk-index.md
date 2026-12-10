# 0008. Own pgvector chunk index instead of Spring AI VectorStore

- Status: accepted
- Date: 2026-12-10
- Amends: 0004

## Context

ADR 0004 planned to store vectors through the Spring AI `VectorStore` abstraction. That store keeps metadata in one JSON column and exposes generic filters. Retrieval needs more:

- status changes (published, archived, recalled) for every chunk of a version in one statement;
- a hard rule that a recalled chunk never becomes retrievable again;
- tenant, space and classification filters on indexed columns;
- full-text search on the same rows for hybrid ranking.

## Decision

indexing-service owns a `chunk_vector` table with one column per Qdrant payload field, a generated `tsvector` column with a GIN index and a `VECTOR(1024)` column with an HNSW index. Access goes through the `ChunkIndex` port; `JdbcChunkIndex` is the pgvector adapter. Embeddings still come from Spring AI through the `Embedder` port.

## Consequences

- Status updates and filters are plain SQL on real columns.
- Phase 2 adds a Qdrant adapter for `ChunkIndex`; the columns map one to one to the payload.
- We maintain the SQL and the vector literal conversion ourselves.
