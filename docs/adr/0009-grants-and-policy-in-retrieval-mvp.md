# 0009. Grants and the access policy live in retrieval-service in the MVP

- Status: accepted
- Date: 2026-12-10

## Context

The target design has grant-service (grant lifecycle) and access-decision-service (OpenFGA plus OPA on the hot path). The MVP runs ten services and neither of these is among them, yet every agent request needs a grant and a contextual decision.

## Decision

- retrieval-service keeps a grant module: request, four-eyes approval, suspension, reinstatement and revocation, stored in `agent_grant`. Activation writes the `consumer` relation with the `active_grant` condition to OpenFGA and publishes `grant.changed`.
- The OPA rule is kept as `services/retrieval-service/policy/retrieval.rego` and mirrored by the pure `AccessPolicy` class, so the hot path needs no OPA call in the MVP.
- Kill-switch state (frozen spaces, recalled versions and chunks) is copied into retrieval-service from events and checked on every request, independently of the index status set by indexing-service.
- OpenFGA results are cached per pod for 30 seconds; each pod consumes `grant.changed` in its own consumer group to clear the cache at once.

## Consequences

- Phase 2 moves the grant module to grant-service and swaps `AccessPolicy` for an OPA adapter behind the same port; the REST contract under `/api/grants` stays.
- The Java rule and the Rego file must change together; the Rego file is the reference.
