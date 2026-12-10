# 0012. API gateway on Spring Cloud Gateway Server WebMVC

- Status: accepted
- Date: 2026-12-10

## Context

The design puts Spring Cloud Gateway with Redis at the edge: routing, JWT validation, rate limiting per client_id and trace propagation. Every service shares the servlet security setup from platform-commons, and the reactive gateway's built-in Redis limiter needs WebFlux.

## Decision

- api-gateway uses Spring Cloud Gateway Server WebMVC (Spring Cloud 2026.0) on virtual threads, with the same JWT validation as the services. Routes are configuration; service URLs come from environment variables.
- Rate limiting is a token bucket per OAuth client (`azp`, else `client_id`) kept in Redis and updated by one Lua script that reads the Redis clock, so all pods share one bucket. Limits have a default and per-client overrides. Over the limit the gateway answers 429 with `Retry-After` and reason `RATE_LIMITED`.
- If Redis is unavailable the request passes and `recanta.gateway.rate_limit.failures` grows: losing the limiter must not stop agent traffic.
- The gateway strips `Recanta-Channel` and `Recanta-Tool`; only mcp-server sets them, on its direct calls to services.
- The gateway serves the RFC 9728 metadata for the public MCP URL, so the `resource_metadata` in its 401 responses leads MCP clients to the authorization server.
- Services still validate every token themselves; the gateway is not a trust boundary on its own.

## Consequences

- Moving to the reactive gateway later means rewriting the limiter filter, not the routes.
- Fail-open limiting needs an alert on the failure counter.
