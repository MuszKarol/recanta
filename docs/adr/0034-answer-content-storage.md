# 0034. Store answer content encrypted, per tenant and only on request

- Status: accepted
- Date: 2026-12-12

## Context

Answer remediation regenerates an answer on the replacement version, so it needs the original question and the old answer. Until now the ledger kept only the SHA-256 of the answer and refused any text. The architecture allows storing content only when enabled, encrypted per tenant, with a retention period, readable by recall-service and the DPO, and with every read audited.

## Decision

- answer-ledger-service accepts `question` and `answer` in a report only for tenants listed in `recanta.ledger.content.tenants` (`ANSWER_CONTENT_TENANTS`). Other tenants get 400, as before. The answer text must hash to `answerHash`, so stored text and receipt describe the same answer. The receipt says `contentStored`.
- Text is encrypted before it reaches the database: OpenBao transit with one key per tenant (`recanta-answers-<tenant>`) in Kubernetes, AES-256-GCM with a per-tenant key derived from `ANSWER_CONTENT_KEY` in compose and tests. The cipher lives in platform-commons (`ContentCipher`), so steward-agent can reuse it for remediation drafts.
- Content is kept for 30 days (`ANSWER_CONTENT_RETENTION`) in `answer_content`, then purged hourly. Expired rows are never returned.
- `GET /api/knowledge/answers/{id}/content?purpose=` needs `answers:remediate` (only the recall-service client has it) or `answers:content` (the `dpo` role, through the console). The purpose is required. Every read, including one that finds nothing, is an `answer.content.read` audit event with the purpose and client.
- The SDKs send content only when asked (`reportWithContent`, `store_content=True`); `report_answer` in mcp-server takes optional `question` and `answer`.

## Consequences

- Hashes only stay the default. A tenant that does not enable storage gets remediation as a notification linking to the new version, as the architecture states.
- Whoever runs OpenBao must create the transit keys and allow the ledger's policy to use them before adding a tenant.
- Agents decide per answer whether to send content. The ledger cannot check that a question is the one actually asked; it only checks the answer against its hash.
- Removing a tenant from the list stops new content; content already stored stays readable until it expires.
