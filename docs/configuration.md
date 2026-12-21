# Configuration

Every service reads its settings from environment variables; the defaults in each `services/<service>/src/main/resources/application.yml` point to the local stack. In Kubernetes, plain values come from `deploy/services/<service>.yaml` and `deploy/environments/<env>/`, secrets from External Secrets.

## Shared by most services

| Variable | Meaning |
| --- | --- |
| `PORT` | HTTP port (8080 in containers) |
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | The service's own PostgreSQL database; the user owns it and is no superuser, so row level security applies |
| `KAFKA_BOOTSTRAP` | Kafka bootstrap servers |
| `OIDC_ISSUER` | Issuer of the user and agent tokens (Keycloak realm URL) |
| `OIDC_TOKEN_URI`, `<SERVICE>_CLIENT_ID`, `<SERVICE>_CLIENT_SECRET` | Client credentials for calls to other services |
| `OPENFGA_URL`, `OPENFGA_STORE_ID`, `OPENFGA_MODEL_ID` | Relationship-based authorization |
| `S3_ENDPOINT`, `S3_ACCESS_KEY`, `S3_SECRET_KEY` | Object storage for documents, anchors and reports |
| `<SERVICE>_URL` | Base URL of another service, such as `RECALL_URL` or `LEDGER_URL` |

## Specific to a few services

| Variable | Service | Meaning |
| --- | --- | --- |
| `VECTOR_DB_URL`, `VECTOR_DB_USER`, `VECTOR_DB_PASSWORD` | indexing, retrieval | pgvector database with the chunk index |
| `MODEL_GATEWAY_URL` | indexing, retrieval, steward-agent | Embeddings and chat models |
| `TEMPORAL_TARGET`, `TEMPORAL_NAMESPACE` | recall, ingestion | Workflow engine |
| `REDIS_URL` | api-gateway, model-gateway | Rate limits and the embedding cache |
| `OPENBAO_URL`, `OPENBAO_TOKEN` | answer-ledger, steward-agent | Keys for stored answer and remediation content; without OpenBao a local key is used |
| `SMTP_HOST`, `SMTP_PORT`, `SMTP_USER`, `SMTP_PASSWORD`, `MAIL_FROM` | notification, recall | Outgoing mail |
| `READ_LINK_SECRET`, `PUBLIC_URL` | notification, recall | Signed read links in notifications |
| `WEBHOOK_SECRET_KEY` | revocation-feed | Encryption of agent webhook secrets |
| `MCP_RESOURCE_URL` | api-gateway, mcp-server | Resource identifier in MCP tokens |
| `TRUSTED_PROXIES` | api-gateway | Proxies whose `X-Forwarded-For` is trusted |

## Common Spring settings

Any Spring Boot property can be set the same way, for example `SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE` or `LOGGING_LEVEL_IO_GITHUB_MUSZKAROL=DEBUG`. Outbox tuning lives under `recanta.outbox.*`: `poll-interval` (500 ms), `batch-size` (100), `retention.published` (7 days) and `retention.inbox` (14 days).

## JVM

Images start the JVM with G1 and a heap of 60% of the container memory limit. The Helm chart adds `-XX:ActiveProcessorCount=2` through `JDK_JAVA_OPTIONS`; change it with the `jvmOptions` value.
