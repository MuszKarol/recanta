# 0006. Identifiers and event topic names

- Status: accepted
- Date: 2026-12-10

## Decision

- Entity ids are prefixed ULIDs: `doc_`, `ver_`, `chk_`, `spc_`, `req_`, `ans_`, `rcl_`, `rev_`, `imp_`. They sort by creation time and are safe in URLs.
- Kafka topics follow `recanta.<domain>.<event>.v<n>`; event names use snake_case. The record key is `tenant_id`.
- Every event is wrapped in `EventEnvelope` with `eventId`, `type`, `occurredAt`, `tenantId` and `traceId`.

## Consequences

Consumers deduplicate on `eventId`. A breaking schema change creates a new topic version.
