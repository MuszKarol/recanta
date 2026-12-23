# 0007. Internal calls over REST in the MVP, gRPC contracts kept

- Status: accepted
- Date: 2026-12-10

## Context

The design uses gRPC for internal hot paths (access-decision `Decide`, lineage `ComputeImpact`). In the MVP, access decisions run as a module of retrieval-service, so the only internal synchronous call is recall-service to lineage-service.

## Decision

- Protobuf contracts live in `contracts/proto` and define the phase 2 services.
- In the MVP, recall-service calls lineage-service over REST with JSON, reusing the same message shapes.
- Events use JSON on Kafka in the MVP. Avro schemas in `contracts/src/main/avro` are the contract; a test keeps the Java records identical to them. Apicurio and binary Avro come with phase 2.

## Consequences

Switching to gRPC and binary Avro changes adapters only. The schema conformance test prevents drift until then.
