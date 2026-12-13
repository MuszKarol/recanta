# 0010. Usage trace chain and answer receipts in the MVP

- Status: accepted
- Date: 2026-12-10

## Context

The trace must be tamper-evident and the ledger must hand agents a receipt they can attach to an answer. The target uses ClickHouse, Kafka partitions as chain boundaries and keys in OpenBao. The MVP runs on PostgreSQL.

## Decision

- One hash chain per tenant. Writers lock the tenant row in `trace_chain_head`, so chain order is deterministic even with several consumers or pods. Usage events are keyed by tenant, so one partition carries one tenant in order.
- Each row hashes a canonical `|`-joined form of its fields with the previous hash (`HashChain.link`). Time enters as epoch milliseconds, so database precision does not change the hash.
- A daily job writes every chain head to a bucket with Object Lock; retention deletes old rows and verification starts from the oldest row left.
- Receipts are compact JWS with EdDSA (Ed25519). The key is an OpenBao transit key when `OPENBAO_URL` is set, otherwise a configured key pair; the public key is served as JWKS at `/api/knowledge/receipts/keys`.
- Answer text and question are not stored in the MVP; the API rejects them. Only the answer hash is kept.
- A report may arrive before its retrieval event; the service waits up to `recanta.trace.request-wait` before answering 422.

## Consequences

- Phase 2 moves rows to ClickHouse with the same columns and moves the ledger to answer-ledger-service; the chain format stays.
- Storing encrypted answer content is a phase 2 feature behind a tenant setting.
