# 0037. Cache embeddings per tenant in model-gateway

- Status: accepted
- Date: 2026-12-14

## Context

The architecture lists Redis as model-gateway's store. Re-indexing a space, publishing a new version that changes a few chunks and the remediation simulator all embed text that was embedded before. Local embedding models are the slowest step of indexing, and external ones are billed per token. A vector is derived from its text and can partly reveal it, so a cache is one more place that holds the data.

## Decision

- model-gateway keeps the vector of each input in Valkey under `recanta:emb:v1:<tenant>:<model>:<sha256 of the input>`. The text itself is not stored. Values are raw floats with a TTL of seven days (`EMBEDDING_CACHE_TTL`).
- Keys include the tenant. Sharing vectors across tenants would let one tenant learn from response times what another has embedded.
- Only requests classified up to Internal are read from or written to the cache (`EMBEDDING_CACHE_MAX_CLASSIFICATION`). Confidential and Restricted inputs are always embedded afresh, so their vectors exist only in the vector store, where recall and RLS apply.
- Authorization and routing run before the cache, so a model a caller may not use is never answered from it. Calls to external models are audited only when something is sent to them.
- A Valkey outage is a miss: requests go to the model and nothing is kept. The connection times out after 200 ms. Cached vectors of another size, left from before a model changed, are replaced.
- Compose and the Helm values turn the cache on; it is off by default for runs without Valkey.

## Consequences

- Re-indexing unchanged Public and Internal content costs a Valkey round trip instead of a model call.
- A recalled document can leave its vectors in the cache until they expire. They cannot be found through the cache, which is keyed by the exact text, and the TTL bounds how long they stay.
- Changing a model's weights without changing its id serves old vectors for up to a week; deployments that do so flush `recanta:emb:v1:*` or give the model a new id.
