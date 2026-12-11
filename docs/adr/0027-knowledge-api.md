# 0027. knowledge-api relays the public agent API

- Status: accepted
- Date: 2026-12-11

## Context

The agent REST API (`contracts/openapi/knowledge-api.yaml`) was served by three services behind the gateway: retrieval-service for search, documents and spaces, the answer ledger for answers, and recall-service for revocations. The architecture puts a knowledge-api service in front of them as the one public contract, versioned with the `API-Version` header, with the same semantics as mcp-server. Every service behind already validates the token, its scopes and the body.

## Decision

- `knowledge-api` (namespace `recanta-access`, port 8103) exposes exactly the agent operations of the contract and relays each to its owner with the caller's own token, as mcp-server does. It adds `Recanta-Channel: REST` and a tool name, so the usage trace tells REST from MCP, and forwards `Recanta-Model`.
- It holds no state and no copy of the contract's types. Status and body come back unchanged, with only `Content-Type`, `Location` and `Retry-After` of the backend headers, so refusals such as `NO_GRANT` reach the client as their owner wrote them.
- Spring's API versioning checks `API-Version`: `1` is supported and the default; any other version gets 400 as problem details.
- A backend that cannot be reached gives 503 with reason `UPSTREAM_UNAVAILABLE`, added to the contract. The request is refused, never answered from elsewhere.
- The gateway sends `/api/knowledge/**` to knowledge-api, except `/api/knowledge/receipts/**`, the public receipt keys, which stay with the ledger. `/api/recalls` stays with recall-service, as it is console API.

## Consequences

- Agents see one service and one contract; the services behind can move without clients noticing.
- Each agent call makes one extra hop inside `recanta-access`.
- Contract validation stays with the owners. A later version of the API can be served side by side with `version = "2"` mappings in knowledge-api.
