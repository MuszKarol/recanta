# Recanta

Knowledge governance layer for AI agents: controls what knowledge agents get, records which answers used it, and recalls it when it turns out wrong, outdated or leaked.

Architecture: [docs/architecture.md](docs/architecture.md), decisions: [docs/adr](docs/adr).

## Requirements

- JDK 25
- Docker
- Node.js 22 (console)
- Python 3.10+ (Python SDK)

## Build and test

```bash
./gradlew build                  # unit tests
./gradlew build -Pintegration    # with Testcontainers tests
```

## Run locally

```bash
./gradlew jibDockerBuild
cd deploy/compose && cp .env.example .env    # replace every change-me
docker compose --profile lite --profile app up -d
```

Details in [deploy/compose/README.md](deploy/compose/README.md).

## Layout

- `services/` - Spring Boot services, `api-gateway` (port 8080) is the entry point
- `platform-commons/` - shared security, audit, outbox and event code
- `contracts/` - Avro, OpenAPI, AsyncAPI and gRPC contracts
- `console/` - Angular web console
- `sdk/` - Java and Python agent SDKs
- `policy/` - OPA Rego policy
- `deploy/` - Docker Compose, Helm charts, Argo CD


## Branches

Work goes to `dev` through pull requests. CI runs on every PR to `dev` and `main`; a green push to `dev` opens a release PR to `main`.
