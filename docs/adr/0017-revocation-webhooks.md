# 0017. Revocation webhooks in a separate feed service

- Status: accepted
- Date: 2026-12-10

## Context

Agents learn about revocations by polling `GET /api/knowledge/revocations` and must acknowledge each one before its deadline. The architecture also asks for push delivery to agents that register a webhook, so the time between a recall and the agent dropping the knowledge does not depend on a polling interval. Webhooks reach hosts outside the platform, which brings retries, secrets and server-side request forgery into scope.

## Decision

- `revocation-feed-service` (namespace `recanta-recall`) projects `AgentChanged` into a table of webhook endpoints and queues one delivery per `RevocationIssued` for agents with an active webhook. Recall and agent registry know nothing about webhooks.
- The body is fixed when the delivery is queued, so every retry sends the same bytes and the same `deliveryId`. Receivers deduplicate on it.
- Bodies are signed like `Recanta-Signature: t=<unix seconds>,v1=<hex HMAC-SHA256 of "t.body">`. Each agent has its own `whsec_` secret, shown once. After a rotation the previous secret stays valid for 24 hours and both signatures are sent. The SDKs verify the signature and a five-minute timestamp window.
- Secrets are sealed with AES-256-GCM under `WEBHOOK_SECRET_KEY`, bound to tenant and agent as associated data.
- Delivery is at least once. Dispatchers lease due rows with `FOR UPDATE SKIP LOCKED`, send outside any transaction and record the outcome in a new one. Retries back off exponentially from 30 s to 30 min, 10 attempts by default. A 2xx ends the delivery; an ACK of the revocation, on either channel, wins over any state.
- An exhausted delivery publishes `RevocationDeliveryFailed` and an audit event. The ACK deadline in recall-service stays the enforcement point; the feed only reports.
- Redirects are not followed. Webhook hosts are limited by the agent registry allow-list, and the network policy allows egress on 443 to public addresses only.

## Consequences

- Polling keeps working; a webhook is an optimisation, not a second source of truth.
- A receiver that answers 2xx without acting still misses the ACK deadline and gets suspended, so the SDK examples acknowledge after handling.
- The webhook egress rule opens port 443 to the internet for this one service; an egress gateway can narrow it to the allow-listed hosts later.
