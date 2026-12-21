<h1 align="center">Recanta</h1>

<p align="center">
  Knowledge governance for AI agents.<br>
  Control what agents may use, trace every answer to its sources, and recall knowledge that turns out wrong, outdated or leaked.
</p>

<p align="center">
  <a href="https://github.com/MuszKarol/recanta/actions/workflows/ci.yml"><img src="https://github.com/MuszKarol/recanta/actions/workflows/ci.yml/badge.svg?branch=dev" alt="CI"></a>
  <a href="https://github.com/MuszKarol/recanta/actions/workflows/security.yml"><img src="https://github.com/MuszKarol/recanta/actions/workflows/security.yml/badge.svg?branch=dev" alt="Security"></a>
  <img src="https://img.shields.io/badge/Java-25-orange" alt="Java 25">
  <img src="https://img.shields.io/badge/Spring_Boot-4.2-6db33f" alt="Spring Boot 4.2">
  <img src="https://img.shields.io/badge/MCP-2026--07--28-blue" alt="MCP 2026-07-28">
  <img src="https://img.shields.io/badge/Angular-console-dd0031" alt="Angular console">
</p>

<p align="center">
  <img src="docs/images/demo.gif" alt="An outdated returns policy is recalled: reach, corrected answers, then the review queue" width="900">
</p>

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

## Screenshots

<table>
  <tr>
    <td width="50%"><img src="docs/images/recall.png" alt="Recall of an outdated returns policy with its reach and affected parties"><p align="center"><sub>Recall: reach and affected parties</sub></p></td>
    <td width="50%"><img src="docs/images/remediation.png" alt="Corrected answers next to the originals"><p align="center"><sub>Answer remediation: corrected answers</sub></p></td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/images/review-queue.png" alt="Review queue with quality, duplicate and PII signals"><p align="center"><sub>Review queue with quality, duplicate and PII signals</sub></p></td>
    <td width="50%"><img src="docs/images/document.png" alt="Document version flagged as a duplicate"><p align="center"><sub>Document version checks</sub></p></td>
  </tr>
</table>

## Quick start

Requires JDK 25, Docker and Node.js 22.

```bash
./gradlew jibDockerBuild
cd deploy/compose && cp .env.example .env    # replace every change-me
docker compose --profile lite --profile app up -d
```

Open http://localhost:4200 and sign in as `anna` (steward) with `DEMO_PASSWORD`. Ports, profiles and demo users: [deploy/compose/README.md](deploy/compose/README.md).

## Development

```bash
./gradlew build                  # unit tests
./gradlew build -Pintegration    # with Testcontainers tests
```

Security, integration and many-case tests are tagged `extended` and stay out of the build and CI. Run them on demand (Docker is needed for the Testcontainers ones):

```bash
./gradlew extendedTest                   # services, platform-commons, Java SDK
(cd console && npm run test:extended)    # console
(cd console && npm run e2e)              # console in Chromium, against a fake login and API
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
| `deploy/` | Docker Compose, Helm charts, Argo CD |

Work goes to `dev` through pull requests. CI runs on every PR to `dev` and `main`; a green push to `dev` prepares a release PR to `main`.

Every service ships a CycloneDX SBOM (`./gradlew cyclonedxBom`, also at `META-INF/sbom` in the jar). The Security workflow scans the SBOMs with Trivy, audits npm and Python dependencies and looks for committed secrets on every PR and weekly; released images are scanned, signed and get an SBOM attestation. Dependabot proposes updates to `dev`.
