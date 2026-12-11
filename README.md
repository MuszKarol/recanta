# Recanta

Knowledge governance layer for AI agents - provenance, usage ledger, recall and provable erasure of knowledge used by LLMs.

Recanta controls what knowledge AI agents receive, records who used it in which answers, and recalls it when it turns out wrong, outdated or leaked: it computes the reach down to answer recipients, blocks further use, notifies agents and people, and drafts the GDPR Art. 33 notification.

Design: [docs/architecture.md](docs/architecture.md). Decisions: [docs/adr](docs/adr).

## Requirements

- JDK 25
- Docker (local stack and integration tests)
- Node.js 22 (console)
- Python 3.10+ (Python SDK)

## Build

```bash
./gradlew build                  # compile and unit tests
./gradlew build -Pintegration    # also Testcontainers tests
```

## Run locally

See [deploy/compose](deploy/compose/README.md): infrastructure in the `lite` profile, the whole system with `app`.

## Layout

| Path | Contents |
| --- | --- |
| `platform-commons/` | JWT resource server, caller context, audit client, event envelope, hash chain |
| `services/` | One Gradle module per service; `api-gateway` (port 8080) is the single entry point, `extraction-service` turns uploads into text with Tika and Tesseract OCR, `cleaning-service` normalizes that text, scores its quality and flags duplicates, `steward-agent-service` proposes recalls when a new version changes what earlier answers said, `recall-service` runs recalls as Temporal workflows, `agent-registry-service` keeps agents and their webhook endpoints, `grant-service` runs the grant lifecycle, `review-service` keeps one review queue for documents, grants and recalls, `access-decision-service` answers access decisions with OpenFGA and OPA, `revocation-feed-service` pushes revocations to those webhooks, `notification-service` reaches people by email, Slack or Teams, `compliance-report-service` drafts GDPR breach notifications for the DPO, `audit-service` keeps the tamper-evident log of human and system actions, `usage-trace-service` chains every retrieval and citation, `answer-ledger-service` records answers and signs receipts, `trace-query-service` answers who used which knowledge, `knowledge-api` is the public REST API for agents, `model-gateway` is the only path to models |
| `policy/` | Rego policy for OPA, with its tests (`opa test policy`) |
| `sdk/java/`, `sdk/python/` | Agent clients: search, answer reporting, revocation polling |
| `console/` | Angular, Bootstrap and SCSS web console for stewards and the DPO |
| `deploy/` | Docker Compose stack, Helm charts, Argo CD applications |
| `build-logic/` | Gradle convention plugins |
| `docs/` | Architecture and ADRs |
