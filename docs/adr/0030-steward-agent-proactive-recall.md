# 0030. steward-agent-service proposes recalls through recall-service

- Status: accepted
- Date: 2026-12-11

## Context

When a new version of a document materially changes its content, answers built on the old version may now be wrong. The architecture asks steward-agent to diff the versions, classify the change with hard rules and a local model, check the reach of the old version, and put an OUTDATED recall proposal with a ready scope and dry run into the review queue. A proposal never runs on its own, and the share of accepted proposals is the classifier's quality metric.

## Decision

- `steward-agent-service` (namespace `recanta-curation`, port 8106, DB `steward`) remembers the anonymized text of each version from `document.pii_processed` and reacts to `version.published` events that carry a previous version.
- Diff: sentences of both texts are aligned with a longest common subsequence; a removed and an added sentence sharing at least half of their words form one MODIFIED change.
- Classification: rules first. A change that only differs in case, spacing or punctuation is cosmetic. Any change to numbers, months or obligation and negation words (Polish and English) is material. Everything else goes to model-gateway with temperature 0 and must return `{"material", "justification"}`. When the model is unavailable the change counts as material with reason `UNASSESSED`, so a person decides instead of nobody.
- Reach: lineage-service computes the impact of the old version over the last 90 days (`STEWARD_REACH_WINDOW`). Only CITED, DELIVERED and PROPAGATED answers count. No reach means no proposal.
- A proposal is a regular OUTDATED recall opened in recall-service by the `steward-agent` service account, scoped to the old version, with the new version as its replacement. Severity is MEDIUM when answers were delivered or left the organization, LOW otherwise. recall-service already assesses reach (the dry run) and sends the recall to review-service, so the steward approves or cancels it in the existing queue. The opener is the service account, so any steward can approve it.
- Every reviewed version gets one `change_review` row with its outcome: PROPOSED, then ACCEPTED or REJECTED from `recall.approved` and `recall.closed`, or COSMETIC, NO_REACH, UNCHANGED, SKIPPED. `GET /api/steward/change-reviews` and `/stats` (scope `recall:read`) expose the history and the acceptance rate.

## Consequences

- No new recall states or events: proposals reuse the recall lifecycle, its audit trail and the four-eyes rules.
- The rules lean towards material: a reworded sentence with the same number stays non-material only if the model says so.
- A proposal is an OPENED recall. Cancelling it in review is the rejection, and its justification is kept on the recall.
- The `recall.suggested` event named in the architecture is not introduced; `recall.opened` with the steward-agent opener plays that role.
- Answer remediation, metadata enrichment and the second PII pass stay for later steps of steward-agent.
- The `steward-agent` service account holds the `steward` realm role, because Keycloak only grants `recall:write` and `recall:read` to that role. Its client scopes still keep it from approving recalls.
- With several tenants, each tenant needs its own client registration, because a client credentials token carries one tenant.
