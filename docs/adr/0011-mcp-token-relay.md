# 0011. MCP token relay and resource metadata

- Status: accepted
- Date: 2026-12-10
- Amends: 0005

## Context

ADR 0005 chose the stateless MCP transport. The server must call retrieval-service and usage-trace-service as the agent's user, and MCP clients must find the authorization server on their own (RFC 9728). Tool methods run on MCP SDK threads, so the Spring Security context of the HTTP request is not reliably visible there.

## Decision

- The server uses the MCP 2026-07-28 protocol (`protocol: MODERN`) on `/mcp`.
- A `McpTransportContextExtractor` copies the validated bearer token and its `model` claim into the MCP transport context. Tools read them from the request context and send them downstream with `Recanta-Channel: MCP`, `Recanta-Tool` and `Recanta-Model`. No thread-locals.
- Downstream errors become MCP tool errors carrying the `reason` code from the problem detail, so the agent sees why a call was refused.
- Tools declare output schemas and return structured content. Search results carry a notice that retrieved text is data, not instructions.
- The protected resource metadata comes from Spring Security's built-in endpoint. Services adjust it through `ResourceMetadataCustomizer` beans; mcp-server announces its public URL, the issuer and its scopes.

## Consequences

- mcp-server holds no state and no credentials of its own; retrieval policy stays in one place.
- retrieval-service takes the model from the token's `model` claim and falls back to the `Recanta-Model` header, which the agent controls. Phase 2 makes the claim mandatory for external models.
