# 0021. compliance-report-service drafts GDPR breach reports

- Status: accepted
- Date: 2026-12-10

## Context

A LEAK recall that exposed personal data is a personal data breach. Under Art. 33 GDPR the controller has 72 hours from awareness to notify the supervisory authority, and under Art. 34 it must inform the data subjects when the risk to them is high. Recall-service and lineage-service already know the reason, the timeline, the affected chunks and their data subjects. The DPO needs a draft built from those facts, room for their own assessment, and an export that can be shown later without doubt about what was known when.

## Decision

- `compliance-report-service` (namespace `recanta-recall`, port 8096) keeps one breach report per LEAK recall. `recall.opened` creates it as PENDING with the recall's awareness time; the deadline is awareness plus 72 hours.
- The timeline is built from events, not by polling: opened, approved, contained, closed, revocation issued and acknowledged, notification sent and read. Measures in the report are summarized from it.
- A scheduler claims due reports (`FOR UPDATE SKIP LOCKED`) and drafts a version once the recall has an impact report. Until then it retries with backoff and never gives up. A cancelled recall with no impact, or an impact with no personal data, ends as NOT_APPLICABLE.
- Facts and assessment are kept apart. Facts come from recall-service and lineage-service (data subject count, data categories, impact hash). The assessment (risk, likely consequences, proposed measures, DPO contact, reason for delay) is written by a person with `recall:dpo`. Every change to either creates a new version with a SHA-256 over both; refreshing facts keeps the assessment.
- The DPO decides, the service does not. NOTIFY or NO_NOTIFICATION needs a justification; RISK or HIGH with NO_NOTIFICATION is refused (Art. 33(1)); a late NOTIFY needs a reason for the delay (Art. 33(1)). Nothing is sent to the supervisory authority: the decision is recorded, audited and published as `breach_report_decided`.
- For Art. 34, the DPO can list the pseudonym tokens of the affected data subjects, only when the risk is HIGH. Turning tokens into people stays in privacy-service (`/api/pseudonyms/reidentify`), which asks for a justification and audits it.
- Exports are DOCX and PDF from one docx4j template in English, citing Art. 33(3)(a)-(d) and Art. 34, and an evidence ZIP with the report, the impact with its verification result, the timeline and a manifest of hashes. Each export is stored in `recanta-breach-reports`, a bucket with object lock (GOVERNANCE, 30 days by default). The stored URI pins the S3 version and the export record keeps its SHA-256; a download verifies the hash and returns it in `X-Content-SHA256`.
- The service calls recall-service and lineage-service with its own client credentials. Its service account gets the `auditor` realm role to pass the role-gated `recall:read` scope, and `impact:subjects` is a new scope only this client has.
- The realm now defines `kc-admin-api` itself, because a realm that lists its own client scopes does not get the built-in one on import, and recall-service and notification-service need it to read users.

## Consequences

- The report is a draft until the DPO decides; legal wording and translations are the DPO's job. Templates are English only for now.
- A delete in the archive bucket only adds a delete marker; reads by pinned version still return the locked object. Retention beyond 30 days or COMPLIANCE mode is a per deployment decision.
- Keycloak user ids appear as actors in the timeline; resolving names is left to the reader.
- The console has no breach report page yet; reports are managed through `/api/breach-reports`.
