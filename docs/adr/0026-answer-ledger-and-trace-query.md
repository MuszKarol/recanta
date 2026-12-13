# 0026. Split the answer ledger and trace queries out of usage-trace-service

- Status: accepted
- Date: 2026-12-11

## Context

In the MVP, usage-trace-service did three jobs: it chained every retrieval into the per-tenant hash chain, it kept the answer ledger with signed receipts, and it served the trace query API. The architecture assigns these to three services in phase 2. The ledger is written by agents on every answer, the query API is read by auditors and the DPO, and the chain must stay a single, deterministic writer per tenant. Keeping them together meant one service had to scale for all three loads and held the receipt signing key next to the chain.

## Decision

- `answer-ledger-service` (namespace `recanta-trace`, port 8101, database `ledger`) owns answers, recipients, deliveries and receipts, and serves `/api/knowledge/answers/**` and `/api/knowledge/receipts/**`. It consumes `knowledge.usage` into its own `retrieval` table and checks reports against that table: the requests must be the caller's, and citations outside them are flagged. It no longer writes to the chain; it publishes `answer.reported`. Retrievals are kept 30 days for reporting.
- `usage-trace-service` keeps the hash chain, anchoring and `/api/trace/verify`. It consumes `answer.reported` and appends one CITED row per cited chunk that the answer's requests retrieved. If those retrievals are not in the chain yet, the event is retried; both services read the same topic, so this is only lag.
- `trace-query-service` (namespace `recanta-trace`, port 8102) serves the rest of `/api/trace`: document, subject, request and agent usage, and statistics. It reads the trace database through a separate read-only pool (a read replica and a SELECT-only role in Kubernetes). Its own database `tracequery` holds only the outbox, so every query is audited through audit-service like any other action. Space visibility is applied in SQL, so a row limit no longer hides visible rows behind invisible ones.
- `/api/trace/stats` returns, for one period of at most 92 days (default 7), counts by type and the top agents and documents in the caller's spaces. Denials carry no space and are left out.
- The gateway routes answers and receipts to the ledger, `/api/trace/verify` to usage-trace-service and every other `/api/trace` path to trace-query-service. mcp-server reports answers to the ledger.

## Consequences

- A CITED row now reaches the chain shortly after the answer is accepted, not in the same transaction. The receipt is issued before that and does not depend on it.
- The receipt signing key and its OpenBao token move to answer-ledger-service; usage-trace-service no longer needs access to OpenBao.
- The `answer`, `answer_recipient` and `answer_delivery` tables stay in the `trace` database, unused. Existing answers must be copied into `ledger` before the old tables are dropped in a later migration; until then idempotent re-reports of old answers get a new answer id.
- Statistics are computed from PostgreSQL on request. Per-day aggregates and ClickHouse come with the move of the trace store.
