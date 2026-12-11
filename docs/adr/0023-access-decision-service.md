# 0023. access-decision-service answers access decisions with OpenFGA and OPA

- Status: accepted
- Date: 2026-12-11

## Context

Until now retrieval-service decided access itself, with the OPA policy mirrored in Java (`AccessPolicy`). Phase 2 asks for one place that answers "may this agent, acting for this user, read this space with this model and purpose", for retrieval and for stewards who need to know why an agent was allowed or denied. The answer is on the search hot path, so it has to be fast and must never fail open.

## Decision

- `access-decision-service` (namespace `recanta-control`, port 8098) serves `POST /internal/access/decide` and `/internal/access/explain` to services holding the `access:decide` scope, and `GET /api/access/explain` through the gateway to the space's stewards and auditors. Each explanation asked by a person is audited. The calls are REST with the message shapes of `access_decision.proto` (ADR 0007).
- A decision runs in a fixed order: blocked agent, then spaces where the agent is a `consumer` and the user a `viewer` (OpenFGA, cached per agent and user), then frozen spaces, then the agent's live grants, then the policy. For each space the grant with the highest level wins.
- The policy lives in `policy/recanta/retrieval.rego` with Rego tests that CI runs (`opa fmt`, `opa test`). OPA evaluates every grant of the request in one call. CI publishes the bundle as the `policy` image, which runs as a sidecar on `127.0.0.1:8181`, so policy and service versions ship and roll back together. Compose mounts `policy/` directly.
- Grants, agent states, frozen spaces and published documents are copied from Kafka events, newest version wins. Each pod also listens in a group of its own and clears its relationship cache when a grant or an agent changes.
- The service fails closed: if OPA does not answer within 500 ms the decision is refused with 503. With `ACCESS_DECISION=service`, retrieval-service asks this service for every request and refuses with 503 `DECISION_UNAVAILABLE` when it gets no answer. It still drops spaces frozen in its own copy, as a second line of defence. `embedded` keeps the Java mirror.

## Consequences

- Each search makes one more internal call. The relationship cache keeps OpenFGA off most requests; grants and the policy are always evaluated fresh.
- A grant or agent change reaches decisions once its event is consumed. A suspended agent is refused within about a second.
- The denial reason comes from the most specific live grant; revoked or expired grants no longer hide why the active one refused.
- `Simulate` is in the contract but not implemented. Decisions are not cached in Redis; that waits for measured latency.
- `AccessPolicy` in retrieval-service has to match the Rego as long as `embedded` mode exists.
