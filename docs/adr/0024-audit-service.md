# 0024. audit-service keeps a hash-chained audit log anchored in WORM storage

- Status: accepted
- Date: 2026-12-11

## Context

Every service already called `AuditClient`, but the events only went to the log of the service that wrote them. The architecture asks for one log of human and system actions that auditors and the DPO can search, where every event holds the hash of the previous one and daily batches go to Object Lock storage. ADR 0004 keeps the MVP on PostgreSQL; OpenSearch is not in the stack yet.

## Decision

- `AuditClient` in platform-commons sends `audit.recorded` events (`recanta.audit.event.v1`) through the service's outbox. Inside a writable transaction the event commits or rolls back with the action it records. Read-only callers and Kafka listeners get a transaction of their own. Services without a database fall back to logging.
- `audit-service` (namespace `recanta-trace`, port 8099) consumes the topic and appends each event to its tenant's chain in PostgreSQL. A row lock on the chain head orders writers across pods. The hash covers the event as a JSON array, so a value cannot move into a neighbouring field. A trigger refuses any update or delete of `audit_entry`.
- Anchoring copies each new part of a chain to `recanta-audit-archive`, a bucket with Object Lock: the entries as NDJSON and a manifest with their last hash. It refuses to copy a part that does not continue the last anchor. It runs daily by default, on one replica: a PostgreSQL advisory lock makes the others skip the run, because a second version of a manifest would look like tampering.
- `GET /api/audit/verify` recomputes the chain, then reads each manifest back from the bucket and compares its last hash with the database. This catches a chain rewritten and rehashed as a whole, which the links alone cannot.
- `GET /api/audit/events` searches by actor, action prefix, resource, service and time, newest first, with a seq cursor. The `audit:read` scope, which Keycloak gives to the dpo and auditor roles, is required. Every search and verification is itself appended to the log, directly rather than through Kafka.

## Consequences

- Order in the chain is the order of arrival at audit-service. `occurredAt` keeps the time of the action, so events from different services can appear slightly out of time order.
- The verifier reads the current version of each manifest. A delete marker or a newer version therefore shows as a mismatch to investigate; the locked original stays in the bucket.
- The database still stores where each manifest lives. A full independent check lists the bucket itself, where Object Lock dates show when each manifest was written.
- Search uses PostgreSQL indexes on actor, resource and action. Full-text search and OpenSearch come with phase 3.
- model-gateway has a small `models` database that holds only the outbox, so denied requests and calls to external models reach audit-service like every other audit event.
