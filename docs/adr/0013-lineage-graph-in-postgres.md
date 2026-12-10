# 0013. Lineage graph projected into PostgreSQL

- Status: accepted
- Date: 2026-12-10

## Context

lineage-service answers "who is affected by this version" from edges owned by other services: chunks (indexing), retrievals (trace), answers and deliveries (ledger), answers that became documents (ingestion) and data subjects (privacy). ADR 0004 keeps the MVP on PostgreSQL.

## Decision

- lineage-service keeps its own projection of those edges, fed by Kafka events with inbox deduplication. It never reads another service's database.
- Ingestion scans extracted text for answer receipts and publishes `answer.reingested`. The receipt signature is not checked there: an edge can only widen a later recall.
- Only answers that cite a recalled chunk carry it to recipients, artifacts and derived versions. Answers that merely had the chunk among their retrievals count, and their agent and user stay at RETRIEVED.
- Deliveries into tickets, documents, APIs and other channels create ARTIFACT parties at PROPAGATED; a delivery to a person makes that person DELIVERED.
- Derived versions are followed breadth first up to a depth limit (default 3, maximum 5) with cycle detection; hitting the limit sets `truncated`.
- An impact report is stored once and never updated (database rules block updates). Its SHA-256 covers a canonical JSON form with sorted keys and millisecond timestamps, and `GET /api/impact/{id}/verify` recomputes it.
- `POST /api/impact` needs the `impact:compute` scope, given to recall-service, stewards and the DPO. The API is internal: the console reaches reach through recall-service, so the gateway has no route to it.
- The REST messages match `contracts/proto/lineage.proto` (ADR 0007).

## Consequences

- Phase 2 moves `chunk_usage` to ClickHouse behind the same `GraphReader`; the calculator does not change.
- Projections lag the source events by consumer delay; a dry run right after a retrieval can miss it, and the report records when it was computed.
