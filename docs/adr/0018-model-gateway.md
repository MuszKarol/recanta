# 0018. model-gateway is the only path to models

- Status: accepted
- Date: 2026-12-10

## Context

Restricted data must reach only local models (vLLM, TEI, Ollama), and the roadmap requires this to hold "by any path", proven by a negative test in CI. Until now indexing-service and retrieval-service called Ollama directly through Spring AI, and retrieval capped what an agent's model may read with `AccessPolicy`. Nothing stopped a service from sending text to a hosted API.

## Decision

- `model-gateway` (namespace `recanta-access`) serves embeddings, reranking and chat under `/api/models`. Every request states the classification of the data it carries; reranking takes the highest of the request and its documents. Callers need the `models:invoke` scope.
- The catalog is configuration, in preference order. Hosting decides the ceiling in code: LOCAL may see Restricted, EXTERNAL at most Internal, whatever `maxClassification` says. A model marked LOCAL must use a host on `MODEL_LOCAL_HOSTS`, so a hosted API cannot be relabelled as local.
- `ModelCatalog` routes a request to the named model or the first eligible one. `GuardedModelInvoker` checks the classification again right before the network call, and an ArchUnit rule keeps it the only caller of model clients.
- Model servers are called over their own protocols (Ollama, OpenAI-compatible, TEI) with a plain `RestClient`, without redirects. Spring AI stays in mcp-server only; its model abstractions do not cover reranking or per-call routing.
- indexing-service sends the document classification. retrieval-service sends queries as Restricted, because their content is unknown and the embedding model must match the index anyway. Both use client-credentials tokens through `ModelGatewayClient` in platform-commons.
- Denials and every call to an external model are audited.
- `recanta-ai` accepts traffic only from model-gateway pods. CI runs a named step with three tests: an exhaustive routing check against external models misconfigured to claim Restricted, an HTTP test that a stub external server receives nothing, and a repository check that deployed catalogs keep Restricted local and that no other module depends on a model starter or reaches `recanta-ai`.

## Consequences

- Adding a model is a catalog entry; adding a protocol is one client class.
- Retrieval's `AccessPolicy` model cap still limits what an agent's own model may read; the gateway covers models the platform calls itself.
- One more hop on the query path; the gateway runs with two replicas and a PDB in the access namespace.
