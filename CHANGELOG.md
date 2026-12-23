# Changelog

All notable changes are listed here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and versions follow [Semantic Versioning](https://semver.org/).

## [Unreleased]

## [0.1.0] - 2026-12-22

First version of the platform.

### Added

- Curation pipeline: upload and source connectors, text extraction with OCR, cleaning, duplicate and quality checks, PII anonymization, human review and indexing in pgvector.
- Agent access: MCP server and Knowledge API with permission-aware retrieval, purpose-bound grants, OPA policy and the access decision service.
- Answer ledger and usage trace with hash chains, anchors and signed receipts.
- Lineage and impact analysis, recalls with approvals, containment, notifications, revocation webhooks and answer remediation by the steward agent.
- Compliance reports for breach notification, audit log and the Angular console.
- Java and Python agent SDKs.
- Docker Compose stack, Helm chart and Argo CD layout; CI with SBOMs, image scanning and optional publishing of signed images.
- At least two replicas of every service in production; scheduled jobs run on one of them.
- Reproducible service images on base images pinned by digest, and versioned releases from Git tags.

### Security

- Tenant isolation with PostgreSQL row level security.
- Request size limits, upload and pipeline status visible only to space viewers, security headers on every console response.

[Unreleased]: https://github.com/MuszKarol/recanta/compare/v0.1.0...HEAD
[0.1.0]: https://github.com/MuszKarol/recanta/releases/tag/v0.1.0
