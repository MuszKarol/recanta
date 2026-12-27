<h1 align="center">Recanta</h1>

<p align="center">
  Knowledge governance for AI agents.<br>
  Control what agents may use, trace every answer to its sources, and recall knowledge that turns out wrong, outdated or leaked.
</p>

<p align="center">
  <a href="https://github.com/MuszKarol/recanta/actions/workflows/ci.yml"><img src="https://github.com/MuszKarol/recanta/actions/workflows/ci.yml/badge.svg?branch=dev" alt="CI"></a>
  <a href="https://github.com/MuszKarol/recanta/actions/workflows/security.yml"><img src="https://github.com/MuszKarol/recanta/actions/workflows/security.yml/badge.svg?branch=dev" alt="Security"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-blue" alt="MIT license"></a>
  <img src="https://img.shields.io/badge/Java-25-orange" alt="Java 25">
  <img src="https://img.shields.io/badge/Spring_Boot-4.2-6db33f" alt="Spring Boot 4.2">
  <img src="https://img.shields.io/badge/MCP-2026--07--28-blue" alt="MCP 2026-07-28">
  <img src="https://img.shields.io/badge/Angular-console-dd0031" alt="Angular console">
</p>

<p align="center">
  <img src="docs/images/demo.gif" alt="An outdated returns policy is recalled: reach, corrected answers, review queue and pipeline" width="900">
</p>

> [!WARNING]
> Early alpha. Not ready for production or for real personal data. Provided as is, without warranty, support or liability, see [LICENSE](LICENSE). It does not replace legal or compliance advice.

## Features

- **Curation pipeline** - extraction, cleaning, duplicate and quality checks, PII anonymization and human review before anything is indexed
- **Agent access** - MCP and REST search on behalf of a user, checked against grants, purpose and classification
- **Answer ledger** - which answer used which chunk, delivered to whom, with a signed receipt
- **Recall** - reach across agents, users and external recipients, approvals, containment, notifications and agent revocations
- **Answer remediation** - corrected answers drafted by the steward agent and approved by a person
- **Local by default** - Restricted data never leaves models hosted in your network

## How it works

```mermaid
flowchart LR
  docs[Documents] --> cur[Curation and review] --> idx[(Index)]
  agent[AI agent] -- MCP / REST --> ret[Permission-aware retrieval] --> idx
  ret --> led[Answer ledger and lineage]
  led --> rcl[Recall and remediation]
  rcl -. revoke, notify, correct .-> agent
```

Details in [docs/architecture.md](docs/architecture.md), decisions in [docs/adr](docs/adr).

| Area | Services |
| --- | --- |
| Curation | `ingestion-service`, `extraction-service`, `cleaning-service`, `privacy-service`, `review-service`, `catalog-service`, `indexing-service` |
| Agent access | `api-gateway`, `knowledge-api`, `mcp-server`, `retrieval-service`, `access-decision-service`, `grant-service`, `agent-registry-service`, `model-gateway` |
| Trace | `answer-ledger-service`, `usage-trace-service`, `trace-query-service`, `lineage-service`, `audit-service` |
| Recall | `recall-service`, `notification-service`, `revocation-feed-service`, `compliance-report-service`, `steward-agent-service` |

Services are Spring Boot 4 on Java 25, talk through Kafka (outbox and inbox) and REST, and keep their own PostgreSQL database. Keycloak issues tokens, OpenFGA and OPA decide access, Temporal runs the recall and document workflows.

## Quick start

Requires JDK 25, Docker and Node.js 22.

```bash
./gradlew jibDockerBuild
cd deploy/compose && cp .env.example .env    # replace every change-me
docker compose --profile lite --profile app up -d
```

Open http://localhost:4200 and sign in as `anna` (steward) with `DEMO_PASSWORD`. Ports, profiles and demo users: [deploy/compose/README.md](deploy/compose/README.md).

## Connecting an agent

Agents search through MCP at `/mcp` or the Knowledge API, then report which chunks their answer used. The SDKs keep the request ids and send only a hash of the answer:

```python
with RecantaClient("https://recanta.example.com", tokens, model="bielik-11b") as recanta:
    session = recanta.session()
    found = session.search("refund period for online orders")
    receipt = session.report(answer, cited, Recipient.user("anna"))
```

[Python SDK](sdk/python/README.md), [Java SDK](sdk/java/README.md), [Knowledge API](contracts/openapi/knowledge-api.yaml).

## Deployment

One Helm chart deploys every service and the console; Argo CD syncs `dev` and `prod` from [deploy/](deploy/README.md). Pods run as non-root on a read-only filesystem with default-deny network policies. Service images are distroless and reproducible from a commit and use base images pinned by digest. They are not published by default: build them yourself, or publish them signed and with an SBOM as described in [CONTRIBUTING.md](CONTRIBUTING.md#release).

## Development

```bash
./gradlew build                  # unit tests
./gradlew build -Pintegration    # with Testcontainers tests
```

Security, integration and many-case tests are tagged `extended` and stay out of the build and CI. Run them on demand (Docker is needed for the Testcontainers ones):

```bash
./gradlew extendedTest                   # services, platform-commons, Java SDK
(cd console && npm run test:extended)    # console
(cd console && npm run e2e)              # console in Chromium: flows, accessibility, screenshots
(cd sdk/python && pytest -m extended)    # Python SDK
./gradlew test extendedTest jacocoTestReport -Pcoverage   # coverage in build/reports/jacoco
```

| Path | Contents |
| --- | --- |
| `services/` | Spring Boot services; `api-gateway` (port 8080) is the entry point |
| `platform-commons/` | Shared security, audit, outbox and event code |
| `contracts/` | Avro, OpenAPI, AsyncAPI and gRPC contracts |
| `console/` | Angular web console |
| `sdk/` | Java and Python agent SDKs |
| `policy/` | OPA Rego policy |
| `deploy/` | Docker Compose, Helm chart, Argo CD |

Every service ships a CycloneDX SBOM (`./gradlew cyclonedxBom`, also at `META-INF/sbom` in the jar). The Security workflow scans the SBOMs with Trivy, audits npm and Python dependencies and looks for committed secrets on every release PR and weekly. Dependabot proposes updates to `dev`.

## Documentation

| Document | Contents |
| --- | --- |
| [Architecture](docs/architecture.md) | Problem, components, data flows and roadmap |
| [Decisions](docs/adr) | Architecture decision records |
| [Configuration](docs/configuration.md) | Environment variables shared by the services |
| [Local stack](deploy/compose/README.md) | Docker Compose profiles, URLs and demo users |
| [Deployment](deploy/README.md) | Helm chart, environments and cluster prerequisites |
| [Contributing](CONTRIBUTING.md) | Setup, branches, commits and pull requests |
| [Security](SECURITY.md) | Reporting vulnerabilities |
| [Changelog](CHANGELOG.md) | Notable changes |

## License

[MIT](LICENSE)
