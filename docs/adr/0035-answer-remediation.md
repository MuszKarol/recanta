# 0035. Remediate answers by asking them again against the replacement

- Status: accepted
- Date: 2026-12-12

## Context

A recall of outdated or wrong knowledge tells people that an answer they received relied on it. They still have to work out the correct answer themselves. With answer content stored (ADR 0034), the platform can do that work: ask each question again against the replacement version and send the difference. The new answer must respect what the original caller may read today, must not reach anyone without a human check, and must not spread questions further than needed.

## Decision

- steward-agent-service starts one remediation run per recall when a recall of type OUTDATED or ERROR is approved. A scheduled worker claims runs with `FOR UPDATE SKIP LOCKED` and a lease, retries outages with backoff and keeps finished answers when a run is retried.
- Inputs come from recall-service (`GET /internal/recalls/{id}/remediation-inputs`, scope `recall:remediate`): the cited answers of the recall, at most 200, with question and old answer read from the ledger under the purpose `remediation of recall <id>`. Only recall-service holds `answers:remediate`, so the ledger keeps a single reader.
- Each question is searched in the replacement version as its original caller: the user an agent acted for, or the agent alone when it acted on its own, as the ledger recorded at report time (`POST /internal/retrieval/simulate`, scope `knowledge:simulate`). retrieval-service asks access-decision-service to simulate the subject (`access:simulate`), records no usage and audits the simulation. No readable chunk gives NO_REPLACEMENT; a denial gives DENIED.
- model-gateway writes the new answer from the chunks only, at temperature 0, with chunks and question passed as delimited data. A second call compares old and new answers. Different figures always count as a change. When the comparison model is unavailable, the answer counts as changed and waits for review. When the writing model is unavailable, the run is retried; answers that still fail on the last attempt are marked FAILED and send the run to review.
- Questions, old and new answers are encrypted with `ContentCipher` (OpenBao transit keys `recanta-remediation-<tenant>`, or `REMEDIATION_CONTENT_KEY` in compose). Stewards read them through `GET /api/steward/remediations/{runId}` with `recall:read`; every reading is audited.
- Changed answers go to review-service as one REMEDIATION review per run, decided by a steward with `recall:approve` (on the recall's spaces when it has any). Stewards may leave single corrections out before deciding. Approval publishes `RemediationApproved` with the answer ids.
- recall-service then fetches the approved texts (`GET /internal/steward/remediations/{runId}/corrections`, scope `remediation:corrections`) and sends each person already notified a CORRECTION notification with only the answers they received. The question is never part of a notification. Each notification gets at most one correction. recall-service keeps approved remediations and a sweep corrects notifications that are delivered after the approval.

## Consequences

- Tenants that do not store answer content get NO_CONTENT for every answer, and the recall notification stays the only remedy.
- A corrected answer is only as good as the replacement and the local model. The review step is required, not optional, and the comparison errs towards showing an answer to the steward.
- People whose notification failed or was only exported get no correction.
- A recall with more cited answers than the cap is marked truncated; the console says so.
- Notification templates may place `{{corrections}}`; templates that do not get the corrected answers appended to correction messages.
