# 0004. PostgreSQL-only stores in the MVP

- Status: accepted
- Date: 2026-12-10

## Context

The target stack uses Qdrant, ClickHouse and OpenSearch. Running all of them for the MVP slows development and does not fit small hardware.

## Decision

In the MVP:

- vectors live in PostgreSQL with pgvector through the Spring AI `VectorStore` abstraction;
- the usage trace and answer ledger live in partitioned PostgreSQL tables;
- full-text search uses PostgreSQL `tsvector`.

Code depends on ports (`VectorStore`, `UsageStore`, `LineageStore`), so phase 2 adds Qdrant and ClickHouse adapters without changing the domain.

## Consequences

The ClickHouse DDL in `docs/architecture.md` stays the phase 2 target. PostgreSQL tables mirror its columns so the migration is a data copy.
