# 0036. Screen anonymized versions with the steward agent before review

- Status: accepted
- Date: 2026-12-14

## Context

privacy-service finds personal data with Presidio and Polish rules. Rules miss names in unusual forms, addresses written as prose and health details. The architecture gives steward-agent-service a second PII pass and metadata suggestions. catalog-service decides whether a version needs a human or is approved automatically, so the second pass must land before that decision.

## Decision

- steward-agent-service reads each `document.pii_processed` version from MinIO and asks the local chat model, through model-gateway, for personal data that is still readable. The text goes in windows of 6000 characters that overlap a little, at most 20 windows. Every call is routed as RESTRICTED: the version is not reviewed yet, so it stays on local models.
- A finding counts only if its text occurs in the anonymized text outside a `[TYPE:token]` pseudonym. Findings the model invents disappear this way. The finding text never leaves the service: `document.screened` carries counts by type and offsets.
- The same model suggests a summary, up to 8 keywords, the language and a classification. A failed suggestion leaves the fields empty and does not hold the version back.
- Every outcome ends in `document.screened`. When the text cannot be read, the model fails or the text is longer than the windows allow, `screened` is false.
- With `CATALOG_SCREENING` on, catalog-service stops at PII_PROCESSED and decides on `document.screened`. A version needs a human when the space's rules say so, when screening is incomplete, when residual personal data was found or when the suggested classification is above the declared one. Suggestions are stored per version, shown on the document page and in the review item, and never applied on their own.
- Compose sets both sides from one `SCREENING_ENABLED` variable so catalog never waits for a disabled agent.

## Consequences

- A model outage sends every new version to a human instead of stalling the pipeline or approving unchecked text.
- Automatic approval now depends on a local model agreeing that the text is clean, which makes it rarer for prose-heavy documents.
- Residual findings are not anonymized by the agent. The reviewer rejects the version or fixes the anonymization profile and uploads again.
- Very long documents always need a human. The window limits are settings.
