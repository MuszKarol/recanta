# 0005. MCP server on Spring AI 2.1, stateless Streamable HTTP

- Status: accepted
- Date: 2026-12-10

## Context

The design planned to start on Spring AI 2.0 and move to the MCP 2026-07-28 server after Spring AI 2.1 GA. Spring AI 2.1.0 is GA as of this ADR.

## Decision

mcp-server uses Spring AI 2.1 with the stateless Streamable HTTP transport, SYNC API. Tools are plain Spring beans annotated with `@McpTool`; the server stays a thin adapter that relays the caller's JWT to retrieval-service.

## Consequences

No sticky sessions; mcp-server scales behind round-robin. A legacy endpoint is not needed unless pilot clients require the 2025-11-25 protocol.
