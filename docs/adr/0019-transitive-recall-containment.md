# 0019. Recall contains knowledge derived from cited answers

- Status: accepted
- Date: 2026-12-10

## Context

An answer that cites recalled knowledge can come back into the catalog as a new document version (a saved answer, a generated report). ingestion-service detects this from the citation receipt and lineage-service records a derivation. `ComputeImpact` already followed these derivations to find exposed parties, but its targets held only the versions in the recall scope, so the copies stayed searchable and agents kept no revocation for them.

## Decision

- Impact targets include every version reached through a derivation from an answer that cited the knowledge, up to the impact depth limit. Each target carries `depth` (0 in scope) and `viaAnswerIds`. Answers that only retrieved the knowledge do not propagate it.
- A derived version that is not indexed yet is still a target, with no chunks, so the catalog blocks it.
- recall-service contains and revokes derived targets like any other: `knowledge.recalled` lists them, and each agent gets a revocation per derived document. The `recall.contained` audit entry names the derived versions.
- Approval roles and space freezing use only the spaces of depth-0 targets. The owners of a space holding a copy do not approve the recall, and their space is not frozen; only the copy is blocked.
- Stored reports without the new fields read as depth 0, so older recalls behave as before.

## Consequences

- A recall that reaches many derived copies blocks all of them at once; the impact report shows how many before anyone approves.
- Containing a derived version blocks the whole version, including content not taken from the recalled source. Restoring it is a new version after review.
- `OUTDATED` recalls still do not contain, so derived copies of outdated knowledge are only reported.
