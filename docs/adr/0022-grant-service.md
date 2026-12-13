# 0022. grant-service owns the grant lifecycle

- Status: accepted
- Date: 2026-12-11

## Context

ADR 0009 kept grants in retrieval-service for the MVP. Phase 2 needs expiry, renewal with a new approval, and grants that follow the agent's state in agent-registry-service. The search hot path should not depend on a call to another service for every request.

## Decision

- `grant-service` (namespace `recanta-control`, port 8097) owns `/api/grants` with the MVP contract, plus `GET /api/grants?status=` as the stewards' review queue and `POST /api/grants/{id}/renew`. The database refuses a grant approved by its own requester.
- OpenFGA holds one `consumer` tuple per agent and space, while grants may overlap. The tuple is derived from all of the agent's grants that hold the relation: its expiry is the latest of theirs, and it is removed only when none is left. OpenFGA will not change a tuple's condition in place, so it is deleted and written again; writes and deletes ignore duplicates and missing tuples. The MVP module had the same bug and is fixed the same way.
- A renewal copies the terms with a later expiry and needs a full approval again; once active it revokes the grant it renews. A scheduler ends grants past their expiry as EXPIRED and removes their tuples.
- grant-service keeps a copy of agents from `agent.changed`, newest version wins. A grant needs a registered, active agent that declares the requested purposes. When the agent is suspended its active grants are suspended, when it is active again they are reinstated, and when it is retired they are revoked. A missed revocation deadline suspends grants as before. Each automatic step lifts only its own suspensions.
- `grant.changed` now carries the grant's terms. With `GRANTS_SOURCE=service`, retrieval-service turns off its grant API and escalation listeners and copies grants from these events into its own table, so the hot path still reads them locally; an older state never overwrites a newer one. `embedded` keeps the MVP behaviour. The gateway sends `/api/grants` to `GRANTS_URL`.

## Consequences

- A grant change reaches search after the event is consumed, usually within a second; the per-pod cache is still cleared by the same event.
- Switching an existing installation to `service` needs its grants copied from the `agent_grant` table of retrieval-service into grant-service first; the columns match, with `renewal_of` empty.
- OPA is still mirrored in Java inside retrieval-service; access-decision-service takes it over next.
