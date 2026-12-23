# 0025. review-service keeps one review queue; owners keep their approval rules

- Status: accepted
- Date: 2026-12-11

## Context

Three services decide on reviews, each with its own rules. catalog-service reviews document versions (a steward of the space, two for Restricted content). grant-service approves grants (stewards of every space, two above Internal). recall-service approves recalls (roles by severity: steward, space owner, DPO). Each kept its own queue and endpoints, so a steward had to look in three places. The architecture asks for one review queue with the four-eyes principle, run as a Temporal service.

## Decision

- `review-service` (namespace `recanta-control`, port 8100) keeps the queue. It does not change documents, grants or recalls. The owner of each subject still decides whether a decision applies.
- When something needs review, the owner publishes `review.requested` with its policy: how many approvals, and which roles qualify. A role is an OpenFGA relation on every space of the item, a token scope, or both.
- review-service checks only what holds for every kind: the item is open, the reviewer did not submit it, has no live decision on it, holds one of the roles, and is a person rather than an agent. It then publishes `review.decision_made`. It forwards the reviewer's scopes that the roles name, because the owner checks scopes the reviewer's token carried.
- The owner applies the decision as if the reviewer had called its own API, under the same rules. After every change it publishes `review.state_changed`: approvals so far, the final status, or a decision it refused and why. Changes made through the owners' own APIs are reported the same way, so the queue stays right when someone bypasses it. A refused decision can be made again.
- Owners check everything before the first write. Their services therefore do not roll back on their own domain exceptions, and a refusal can be reported in the transaction that received the decision.
- The gateway sends `/api/reviews` to review-service. The owners' endpoints stay for direct use and for scripts. Grants and recalls gain a `reject` operation, so a rejection is told apart from a withdrawal.
- A scheduled sweep marks open items past their due time and audits each one once. Temporal is not used for this.

## Consequences

- A decision is accepted with 202 and shown as pending until the owner reports back, normally within a second. A reviewer can see in the queue why a decision was refused.
- Policy stays in one place per kind. review-service never needs to know why a Restricted document needs two approvals.
- review-service's eligibility check runs ahead of the owner's. If the two ever disagree, the owner wins and the queue shows a refusal.
- A closed item stays closed until its owner asks for review again. A late report, such as a recall cancelled after its rejection, does not reopen it.
- Remediation reviews use the same contract once steward-agent-service proposes them.
- The overdue sweep only marks items. Reminders by notification-service, and escalation as Temporal timers, come when they are needed. Recalls already escalate inside their own workflow.
