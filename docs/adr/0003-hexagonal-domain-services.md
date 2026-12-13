# 0003. Hexagonal architecture for domain services

- Status: accepted
- Date: 2026-12-10

## Context

The MVP runs 10 services; the remaining 14 functions live as modules inside them and are extracted later. Stores also change between phases (pgvector to Qdrant, PostgreSQL to ClickHouse).

## Decision

Services with a real domain (catalog, retrieval, lineage, recall, and later grant and access-decision) use packages:

- `domain` - entities, value objects, domain services; no Spring, no persistence annotations
- `application` - use cases and ports (`port.in`, `port.out`)
- `adapter.in` - REST, gRPC, MCP, Kafka listeners
- `adapter.out` - JPA, JDBC, Kafka, HTTP clients

ArchUnit tests in each service enforce that `domain` depends on nothing outside the JDK and `platform-commons` value types, and that `application` does not depend on adapters. Processing workers (ingestion, indexing, privacy) use a simple layered structure.

## Consequences

Extracting a module into its own service means moving adapters. Domain tests run without Spring or Docker.
