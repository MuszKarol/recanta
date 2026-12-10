# 0020. notification-service delivers recall notifications

- Status: accepted
- Date: 2026-12-10

## Context

In the MVP, recall-service sends plain email with templates shipped in its image and answers the read links itself. Phase 2 adds Slack and Teams, and the templates have to be approved by a steward, not by whoever builds the image. Recall-service already holds the workflow, the recipients and the approval of each send; channel integrations and their retries do not belong in it.

## Decision

- `notification-service` (namespace `recanta-recall`) owns templates, channels, retries and read confirmations. recall-service keeps deciding who is notified and when; the steward still approves each send after a preview.
- With `NOTIFICATION_DELIVERY=service`, recall-service publishes `notification.requested` through its outbox for the first message and for the one reminder. It carries template values, not text, and no read link. Notifications move DRAFT, QUEUED, then SENT or FAILED from `notification.sent` and `notification.failed`; `notification.read` marks them READ and stops the reminder. `direct` keeps the MVP behaviour.
- Templates are versioned per tenant and recall type. Only known placeholders are accepted and the body must contain `{{readLink}}`. Another person with `recall:approve` approves a draft; the author cannot, and the database enforces it as well. One version per type is approved at a time. Without an approved template a dispatch waits and retries, and recall-service's preview answers 409, so the steward sees the gap before approving the send.
- Channels are tried in order within one attempt: the person's `notification_channel` attribute in Keycloak if the tenant allows it, then the tenant's order (`NOTIFICATION_CHANNELS`, default EMAIL). Slack sends a direct message from the bot, by `slack_user_id` or by email lookup. Teams posts an Adaptive Card to the tenant's workflow webhook with the person in `recipient`; the workflow must deliver it as a one-to-one chat, because a channel would show one person's notification to everyone in it.
- When every channel fails the attempt is retried with backoff (`RetryPolicy`, now in platform-commons). A person with no address fails at once. Sends, failures and reads are audited.
- Read links keep the MVP format. The gateway sends `/api/notifications/*/read` to `NOTIFICATION_READS_URL`, which has to point at the service that sent the messages.
- Egress is SMTP plus public HTTPS on 443 for Slack and Teams, with private ranges excluded.

## Consequences

- A recall's notification state now depends on Kafka between two services; the outbox and inbox keep it exactly-once in effect, and FAILED stays visible in the recall report.
- Messages to Slack and Teams leave the organisation's mail system. Templates should name the recall and link to the details rather than repeat sensitive content, and a tenant can restrict its channels to EMAIL.
- Teams webhook URLs are per tenant secrets (`RECANTA_NOTIFICATIONS_TEAMS_WEBHOOKS_<TENANT>`).
- The console has no template editor yet; templates are managed through `/api/notification-templates`.
