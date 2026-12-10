# 0014. Recall workflow on Temporal

- Status: accepted
- Date: 2026-12-10

## Context

A recall runs for hours or days: reach is computed, people approve it, knowledge is blocked, agents must acknowledge revocations before a deadline, recipients get notified and reminded, and for a leak of personal data the GDPR Art. 33 clock runs 72 hours from awareness. Steps call other services and send email, so each must survive restarts and retry without doing anything twice.

## Decision

- One Temporal workflow per recall, with the recall id as workflow id. Approvals, cancellation, notification approval, acknowledgements and closing arrive as signals; `status()` is a query.
- The Temporal SDK is wired by hand (`WorkflowServiceStubs`, `WorkflowClient`, a worker started by a `SmartLifecycle`) instead of the Spring Boot starter, which does not yet follow Boot 4.
- Activities delegate to `RecallSteps`, one transaction each, so a state change and its outbox event commit together. Every step is idempotent and takes the workflow's time, so deadlines follow workflow timers, not the worker clock.
- Signals are sent after the caller's transaction commits; starting the workflow stays inside it, so a failed start rolls the recall back.
- Nothing changes before approval: the dry run only computes reach. Severity decides approvers: LOW and MEDIUM a steward; HIGH a steward and a space owner; CRITICAL a steward and the DPO. Each role needs a different person, and the person who opened the recall cannot approve it.
- Recall types set the plan: ERROR, POISONED and UNAUTHORIZED block knowledge and notify from DELIVERED; OUTDATED blocks nothing and notifies from CITED; LEAK also freezes the affected spaces and starts the breach clock when the reach contains data subjects.
- Revocations are issued per agent and recalled document, with an acknowledgement deadline by severity (72, 24, 8, 4 hours). A missed deadline publishes `revocation.overdue`; retrieval suspends the agent's grants until it acknowledges.
- Notifications are drafted first, and the steward approves a rendered sample before anything is sent. People without a verified email in Keycloak, and external recipients, go to export. Unread emails get one reminder after 48 hours; read links carry an HMAC token instead of a login.
- The breach clock emails the DPO at 24, 48, 66 and 72 hours and keeps running after the recall closes. The system never notifies the supervisory authority itself.
- recall-service calls lineage-service with client credentials. A token carries one tenant, so each tenant can map to its own client registration.

## Consequences

- Temporal becomes a runtime dependency of recall-service; the rest of the platform does not use it.
- The in-memory Temporal test server runs the whole lifecycle with time skipping, so tests cover deadlines and reminders without waiting.
- Changing `RecallWorkflowImpl` needs Temporal versioning once recalls are running in production.
