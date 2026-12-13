# Recanta - System Architecture

Version 1.1 · 2026-12-10

## Goals and principles

Recanta (formerly the working names Knowledge Vault and Corrigo) controls what knowledge AI agents receive and lets you **recall** it when it turns out wrong, outdated or leaked. Within minutes it shows who built which answers on it, blocks further use, notifies recipients and agents, and drafts a personal data breach notification for the supervisory authority (UODO in Poland).

The market filters knowledge "forward": it removes stale documents from the index and enforces permissions. Nobody handles the "backward" direction, i.e. answers already given based on bad knowledge. Today this is done by hand, with screenshots and chat exports, while the GDPR gives 72 hours to notify a breach.

Design principles:

- **Deny by default** - no agent sees anything without a grant issued by a human.
- **Human in the loop** - a document reaches the index only after a privacy check, and every recall and every notification is approved by a human.
- **Single gateway for AI** - LLMs never connect to the vector database directly, only through retrieval-service.
- **Permission intersection** - an agent acting on behalf of a user sees only what both the agent and the user can see.
- **Lineage down to the recipient** - from document version through chunk, retrieval and answer to the person and the artifact the answer ended up in.
- **Recall is a system operation** - a recall is an object with a lifecycle, scope and evidence, not a playbook in a spreadsheet.
- **Vectors inherit the source classification** - embeddings are treated as sensitive data.

## Competition and differentiators

Every building block of the vault already exists separately, often as open source. I found no product that handles recalling knowledge after the fact, meaning reach down to answer recipients and remediation actions.

| Category | Examples | What they do | What is missing |
| --- | --- | --- | --- |
| Permission-aware search and MCP | [Glean](https://docs.glean.com/administration/platform/mcp/security), Onyx, [OpenDocuments](https://github.com/joungminsung/OpenDocuments) | Source permissions, MCP server, audit logs | Backward reaction to bad knowledge |
| Curation with approval | [OpenRAG](https://github.com/marketcalls/openrag), [RAGler](https://scrobot.github.io/ragler/) | Review before indexing | Agent grants, recipient trace |
| Data privacy for LLMs | Skyflow, [Protecto](https://www.protecto.ai/solutions/secure-ai-data-pipelines/), Limina | PII masking and vault | Reach and recall |
| MCP gateways | IBM ContextForge, SentinelGate, mcpgate | Policies and audit of tool calls | Awareness of document versions |
| Signed answer receipts | [answerproof](https://github.com/royalpinto007/answerproof), [Provenex](https://pypi.org/project/provenex-core/0.8.2/) | Proof of which sources went into an answer | Remediation, reach across many answers |
| Governance in the Microsoft ecosystem | Microsoft Purview | Labels, agent audit | M365 only; incidents handled with playbooks |

Recanta differentiators:

- Backward recall with reach down to the recipient and artifact, not just the document.
- Revocation list for agents with acknowledgement (ACK); a missing ACK suspends the agent's grant.
- Answer remediation: regeneration on the new version and a diff for review.
- Draft GDPR Art. 33 notification with a 72-hour clock, computed from trace data.
- Per-agent grants with purpose, classification limit and model list, plus Polish PII.

Caveat: not finding a competitor does not prove there is none. The need must be confirmed through interviews (plan in the Risks section).

## Name and repository

Product: **Recanta**, from *recant*, to publicly take back something you said. That is exactly what the system does with knowledge AI has already used.

- Repository: currently `MuszKarol/recanta`, target `recanta-ai/recanta` in the GitHub organization `recanta-ai` (monorepo).
- GitHub search on 2026-12-10 finds one other repository with this name: `VikingCoder77/recanta`, a local-first memory and knowledge tool for AI with 1 star. The space overlaps, so check the trademark in EUIPO and domain availability before going public.

GitHub repository description: *Knowledge governance layer for AI agents - provenance, usage ledger, recall and provable erasure of knowledge used by LLMs.*

```
recanta/
├── platform-commons/        # security, audit client, event schemas, tracing
├── services/
│   ├── ingestion-service/
│   ├── retrieval-service/
│   ├── recall-service/
│   └── ...                  # one Gradle module per service
├── contracts/               # OpenAPI, AsyncAPI, Avro, Protobuf
├── console/                 # Angular + Bootstrap + SCSS
├── sdk/                     # Java and Python agent SDK
├── deploy/                  # Helm charts, Argo CD apps
└── docs/adr/                # architecture decision records
```

Base package: `ai.recanta` if you register the recanta.ai domain, otherwise `io.github.muszkarol.recanta`.

## High-level architecture

```mermaid
flowchart LR
  agents[AI agents and apps] --> gw[api-gateway]
  console[console] --> gw
  gw --> mcp[mcp-server]
  gw --> kapi[knowledge-api]
  mcp --> ret[retrieval-service]
  kapi --> ret
  ret --> acd[access-decision-service]
  acd --> fga[(OpenFGA)]
  acd --> opa[(OPA)]
  ret --> vec[(Qdrant / pgvector)]
  ret -- knowledge.usage --> kafka{{Kafka}}
  kafka --> trace[usage-trace-service]
  kafka --> ledger[answer-ledger-service]
  trace --> lin[lineage-service]
  ledger --> lin
  subgraph curation[Curation]
    ing[ingestion-service] --> ext[extraction-service] --> cln[cleaning-service] --> prv[privacy-service] --> rev[review-service] --> idx[indexing-service]
    cat[catalog-service]
  end
  idx --> vec
  rcl[recall-service] --> lin
  rcl -- RECALLED --> cat
  rcl -- suspend --> grant[grant-service]
  rcl --> rfeed[revocation-feed-service]
  rcl --> notif[notification-service]
  rcl --> comp[compliance-report-service]
```

Agents enter through the gateway into mcp-server or knowledge-api. retrieval-service asks access-decision for access and publishes usage events, from which the ledger and lineage build the graph. recall-service sets the RECALLED status in curation and suspends grants in access control. A dashed border marks a service extracted in phase 2 or 3; in the MVP its function runs as a module of another service. Data stores are listed in the stack table.

## Microservices

The target system has 24 microservices in five domains plus an API Gateway. The MVP runs 10 of them: the remaining functions live in the MVP as modules inside the listed services and are extracted in later phases. Thanks to hexagonal architecture, extracting a module means moving adapters, with no changes to the domain.

Synchronous: REST externally, gRPC internally. Asynchronous: Kafka with topics named `recanta.<domain>.<event>.v1` and the outbox pattern. Multi-step workflows (document pipeline, recall) are run by Temporal.

| Service | Domain | Phase | Responsibility | Technology | Data |
| --- | --- | --- | --- | --- | --- |
| api-gateway | Edge | MVP | Routing, JWT validation, rate limiting per client\_id, traceparent propagation | Spring Cloud Gateway | Redis |
| ingestion-service | Curation | MVP | Upload, connectors, file versioning, workflow start; in the MVP also extraction | Spring Boot, Spring Batch, Temporal | MinIO, PostgreSQL |
| extraction-service | Curation | 2 | Parsing, OCR, metadata, tables | Apache Tika + Tesseract | MinIO |
| cleaning-service | Curation | 2 | Normalization, deduplication, quality scoring | Spring Boot | PostgreSQL |
| privacy-service | Curation | MVP | PII detection, anonymization, pseudonyms; count of data subjects (for GDPR) | Spring Boot + Presidio with Polish rules | PostgreSQL, OpenBao |
| indexing-service | Curation | MVP | Chunking, embeddings, point statuses (PUBLISHED, RECALLED) | Spring AI 2.0 | Qdrant |
| catalog-service | Curation | MVP | Spaces, documents, versions, classification; in the MVP also the review queue | Spring Boot, JPA | PostgreSQL, OpenSearch |
| review-service | Curation | 2 | Review queue for documents, grants, recalls and remediations; four-eyes principle | Spring Boot + Temporal | PostgreSQL |
| steward-agent-service | Curation | 3 | Local agent: metadata, second PII pass, semantic version diff, corrected answers | Spring AI 2.0 + vLLM/Ollama | PostgreSQL |
| mcp-server | AI access | MVP | MCP tools and resources, including report\_answer and the revocation list | Spring AI MCP server | - |
| knowledge-api | AI access | 2 | Public REST API and SDK; relays each operation to its owner (ADR 0027) | Spring Boot, OpenAPI 3.1 | - |
| retrieval-service | AI access | MVP | Hybrid search, filters, redaction, usage events; in the MVP also access checks | Spring AI 2.0, Resilience4j | Qdrant, OpenSearch |
| model-gateway | AI access | 2 | Embeddings, rerankers, LLMs; routing by classification | Spring AI 2.0; vLLM, TEI | Redis |
| access-decision-service | Access control | 2 | Hot-path decisions, explanations, kill switch | Spring Boot (gRPC) + OpenFGA + OPA | Redis |
| grant-service | Access control | 2 | Grant lifecycle, suspension for missing revocation ACK | Spring Boot | PostgreSQL, OpenFGA |
| agent-registry-service | Access control | 2 | Agents, owners, purposes, webhook endpoints, Keycloak clients | Spring Boot | PostgreSQL |
| usage-trace-service | Trace and ledger | MVP | Retrieval events with JWT identity, hash chain; citations from the ledger | Spring Boot, Spring Kafka | ClickHouse, MinIO |
| answer-ledger-service | Trace and ledger | 2 | Answers, recipients, deliveries, signed receipts, encrypted content | Spring Boot | PostgreSQL, ClickHouse, OpenBao |
| trace-query-service | Trace and ledger | 2 | Trace API, GDPR Art. 15 reports, statistics | Spring Boot | ClickHouse |
| audit-service | Trace and ledger | 2 | Log of human and system actions | Spring Boot | OpenSearch, MinIO |
| lineage-service | Recall | MVP | Dependency graph, reach (blast radius), impact snapshots | Spring Boot (gRPC) | ClickHouse, PostgreSQL |
| recall-service | Recall | MVP | Recall lifecycle as a workflow, 72 h clock; in the MVP also email notifications | Spring Boot + Temporal | PostgreSQL |
| revocation-feed-service | Recall | 2 | Revocation list, signed webhooks, ACK, escalations | Spring Boot | PostgreSQL, Redis |
| notification-service | Recall | 2 | Email, Slack, Teams; templates approved by the steward; acknowledgements | Spring Boot | PostgreSQL |
| compliance-report-service | Recall | 3 | Draft Art. 33 and 34 notifications, DOCX/PDF export | Spring Boot, docx4j | PostgreSQL, MinIO |

Services with a real domain (catalog, grant, access-decision, retrieval, lineage, recall) use hexagonal architecture internally, with boundaries enforced by ArchUnit. Processing workers use a simple layered structure.

The shared `platform-commons` module provides: Spring Security configuration (JWT resource server), the audit client, event schemas (Avro), tenant/user/agent context propagation and observability.

## Feature-to-microservice map

Each feature has one owner (the first service listed); the other services cooperate through events or gRPC. Details of the recall features are in the sections after Usage trace.

| Feature | How it works (summary) | Services | Events and API |
| --- | --- | --- | --- |
| Knowledge curation | Upload, extraction, PII, review, index, version publication | ingestion, extraction, privacy, review, indexing, catalog | document.uploaded, document.pii\_processed, document.approved, version.published |
| Grants and access decisions | Per-agent grant; agent and user intersection; OPA computes max classification | grant, agent-registry, access-decision | grant.approved, grant.revoked, grant.suspended; gRPC Decide |
| Access via MCP and REST | Search, documents, answer reports, revocation list | mcp-server, knowledge-api, retrieval, model-gateway | knowledge.retrieved; MCP tools |
| Usage trace | One event per retrieval, identity from the JWT | usage-trace, trace-query | knowledge.usage.v1 |
| Answer ledger | Agent reports the answer, recipients and delivery target | answer-ledger | answer.reported, answer.delivered |
| Graph and reach | Links versions to recipients, computes blast radius | lineage | lineage.edge.added; gRPC ComputeImpact |
| Recall | Scope, dry run, approval, containment, notifications, remediation, closure | recall, lineage, catalog, access-decision | recall.opened, recall.approved, knowledge.recalled, recall.closed |
| Agent revocation list | Feed, webhook, ACK; missing ACK suspends the grant | revocation-feed, grant | revocation.issued, revocation.acked |
| Notifications | Approved templates sent to recipients and agent owners | notification | notification.sent, notification.read |
| Answer remediation | Regeneration on the new version, diff, review | steward-agent, retrieval, review | remediation.proposed, remediation.approved |
| GDPR notification | Draft Art. 33 and 34 from reach data, 72 h clock | compliance-report, recall | breach.report.drafted |
| Proactive recall | Semantic version diff, recall proposal | steward-agent, lineage, review | version.published, recall.suggested |
| Audit | Human actions and decisions | audit | \*.approved, \*.revoked, \*.suspended |

## Knowledge processing pipeline

```mermaid
flowchart LR
  U[UPLOADED] --> E[EXTRACTED] --> C[CLEANED] --> P[PII_PROCESSED]
  P -->|Confidential, Restricted or no auto rule| R[IN_REVIEW]
  P -->|low risk + steward rule| A[APPROVED]
  R -->|approve| A
  R -->|reject| X[REJECTED]
  A --> I[INDEXED] --> PUB[PUBLISHED]
```

Each step is an activity in a Temporal workflow and an event in Kafka. A low-risk document can pass through an automatic rule set by the steward, while Confidential and Restricted always wait for a human.

## Access control for LLMs

Access has two layers: OpenFGA answers "who has a relationship with what" (Zanzibar-style ReBAC), and OPA answers "is it allowed in this context" (model, purpose, classification). An AI agent is a first-class identity with an owner, not an anonymous API key.

### Human roles

| Role | Can | Cannot |
| --- | --- | --- |
| Space owner | Everything in the space, assigning roles | Approve their own grant for Restricted (four eyes) |
| Steward | Review documents, anonymization profiles, approve grants | Change roles |
| Editor | Add and edit documents | Publish without review when the space requires it |
| Viewer | Read published knowledge | Share it with agents |
| Auditor / DPO | Read the audit log and reports | Read document content |
| Platform admin | Configure the platform | Read content without an assigned role (separation of duties) |

### Agent grant

A grant is an agreement between a human and an agent: which space, for what purpose, up to which classification, in what form and until when.

| Field | Example |
| --- | --- |
| agent | support-bot (owner: support team) |
| spaces | Product documentation, Ticket base |
| purpose | customer-support |
| max classification | Internal |
| anonymization level | pseudonyms only |
| allowed models | local + one selected external provider |
| validity | expiry date; renewal requires new approval |
| limits | queries per minute, chunks per answer |
| approvers | steward + owner for Confidential and above |

### OpenFGA model

```
model
  schema 1.1

type user
type group
  relations
    define member: [user]
type agent
  relations
    define owner: [user]
type space
  relations
    define owner: [user]
    define steward: [user, group#member] or owner
    define editor: [user, group#member] or steward
    define viewer: [user, group#member] or editor
    define auditor: [user, group#member]
    define consumer: [agent with active_grant]
type document
  relations
    define space: [space]
    define viewer: viewer from space
    define consumer: consumer from space

condition active_grant(now: timestamp, expires_at: timestamp) {
  now < expires_at
}
```

### OPA contextual rule

OPA computes the maximum classification for a given request. The result goes into the search filter, so a chunk above the limit never leaves the vector database.

```rego
package recanta.retrieval

import rego.v1

# 0 Public, 1 Internal, 2 Confidential, 3 Restricted
default max_level := -1

max_level := min({input.grant.max_level, model_cap}) if {
    input.grant.active
    input.purpose in input.grant.purposes
}

model_cap := 3 if input.model.hosting == "local"
model_cap := 1 if input.model.hosting == "external"
```

### Agent request path

1. The agent calls the MCP tool `search_knowledge` with a token obtained via token exchange (RFC 8693): the identity of the agent plus the user it acts for.
2. The API Gateway validates the JWT from Keycloak and forwards the agent/user/tenant context.
3. retrieval-service gets from access-decision-service the list of spaces where the agent is `consumer` **and** the user is `viewer` (two `ListObjects` calls in OpenFGA, intersected). The result is cached briefly and invalidated by the `grant.revoked` event.
4. OPA computes `max_level` for the model and purpose. No grant or `-1` ends the request with a denial and a reason code.
5. Hybrid search in Qdrant (dense + sparse) with a payload filter: `space_id IN allowed`, `classification <= max_level`, `status = PUBLISHED`, `tenant_id`.
6. Reranking via model-gateway, then a re-check of every chunk (defense in depth) and redaction of the result to the anonymization level of the grant.
7. The response contains content marked as data (not instructions) plus citations: document, version, catalog link.
8. The `knowledge.retrieved` event (agent, user, purpose, returned chunks, decision) goes to Kafka and usage-trace-service (details in the Usage trace section). Denials are audited the same way.

### Kill switch and oversight

- Revoking a grant, blocking an agent or freezing a space takes effect from the next request: the event clears the cache in all retrieval-service pods.
- "Why does agent X see document Y" - access-decision-service returns the relationship path from OpenFGA and the OPA rule result.
- The oversight dashboard shows which agent uses which knowledge and alerts on anomalies (sudden query spikes, reaching into new spaces, many denials).

## API and MCP

Agents and applications have two entry points with the same semantics: REST (knowledge-api) and MCP (mcp-server). Both are stateless and pass the JWT on to retrieval-service (token relay), which validates it again, so an adapter cannot impersonate another user. Every response contains a `requestId`, the id of the event in the usage trace.

### REST (knowledge-api)

| Method and path | Description | Scope |
| --- | --- | --- |
| POST /api/knowledge/search | Search with filters (spaces, tags, dates) | knowledge:search |
| GET /api/knowledge/documents/{id} | Document in its anonymized version with metadata | knowledge:read |
| GET /api/knowledge/spaces | Spaces available to the caller | knowledge:search |
| POST /api/knowledge/answers | Answer report: citations, recipients, deliveries; returns a signed receipt | knowledge:report |
| POST /api/knowledge/answers/{id}/deliveries | Add a delivery to an existing answer | knowledge:report |
| GET /api/knowledge/revocations?since={cursor} | Revocation list for the agent | knowledge:search |
| POST /api/knowledge/revocations/{id}/ack | Acknowledge removal of recalled knowledge | knowledge:report |
| POST /api/recalls | Open a recall (console, steward, DPO) | recall:write |
| GET /api/recalls/{id}/impact | Recall reach (dry run) | recall:read |
| GET /api/trace/\*\* | Trace queries, routed to trace-query-service | trace:read |

The agent-facing API lives under `/api/knowledge`, so the gateway can route it apart from the console API (`/api/spaces`, `/api/documents`) served by catalog-service and the review queue (`/api/reviews`) served by review-service.

Versioning uses the built-in API versioning in Spring Boot 4 (`API-Version` header), the contract is in OpenAPI 3.1, and Java and Python clients are generated from it.

### MCP (mcp-server)

The target is the MCP 2026-07-28 specification, informally called "MCP 2". It is stateless: there is no `initialize` handshake and no `Mcp-Session-Id` header, and every request carries the protocol version and client capabilities. As a result mcp-server scales on Kubernetes like any stateless service behind round-robin, without sticky sessions.

Spring AI has a "modern" server for 2026-07-28 in the 2.1 line, which is still in development; it requires MCP Java SDK 2.2+ and supports only the SYNC API. Plan: start on stable Spring AI 2.0.x with stateless Streamable HTTP (2025-11-25), move to modern after 2.1 GA, and run two endpoints during the transition: `/mcp` (2026-07-28) and `/mcp/legacy`.

| Tool | Arguments | Returns |
| --- | --- | --- |
| search\_knowledge | query, spaces?, topK? | Chunks with citations (documentId, versionId, chunkId, catalog link) and requestId |
| get\_document | documentId, version? | Document anonymized to the level of the grant |
| list\_spaces | - | Spaces available to the agent on behalf of the user |
| report\_answer | requestIds, answerHash, citedChunkIds, recipients, deliveries | answerId and a signed receipt |
| ack\_revocation | revocationId, removedCount | ACK confirmation |

MCP resources: `recanta://spaces/{spaceId}`, `recanta://documents/{documentId}` and `recanta://revocations` (revocation list from a cursor). Tool results are typed (structured output), and content is marked as data, not instructions.

### Agent authentication

- knowledge-api and mcp-server are OAuth 2 resource servers, with Keycloak as the authorization server. mcp-server publishes Protected Resource Metadata (RFC 9728), so an MCP client discovers Keycloak on its own.
- Agent acting on its own: client credentials. Agent acting for a user: token exchange (RFC 8693), where `sub` is the user and `act.sub` is the agent.
- Tokens have an audience restricted to knowledge-api and mcp-server and a short lifetime.
- Keycloak mappers add the `tenant_id` and `purpose` claims (purpose from the grant).

Sources: [MCP 2026-07-28](https://blog.modelcontextprotocol.io/posts/2026-07-28/), [Spring AI: MCP 2026-07-28 servers](https://docs.spring.io/spring-ai/reference/2.1/api/mcp/mcp-modern-server-boot-starter-docs.html)

## Usage trace

Every retrieval of knowledge by an agent and every confirmed use of it in an answer is recorded as an event with the identity taken from the JWT. The trace answers: who (user and agent), which knowledge (document, version, chunk), when, for what purpose and under which grant.

```mermaid
sequenceDiagram
  participant Agent
  participant MCP as mcp-server
  participant Ret as retrieval-service
  participant K as Kafka
  participant Tr as usage-trace-service
  participant Q as trace-query-service
  Agent->>MCP: search_knowledge (JWT: sub, act.sub, tenant_id, purpose)
  MCP->>Ret: token relay
  Ret->>Ret: validate JWT, build CallerContext
  Ret->>K: knowledge.usage (RETRIEVED or DENIED)
  Ret-->>Agent: chunks + citations + requestId
  Agent->>MCP: report_answer(requestIds, citedChunkIds, recipients)
  MCP->>K: answer.reported (CITED)
  K->>Tr: consume, hash chain, store
  Q->>Tr: who used document X?
```

Retrieval and citation are two separate events: an agent may retrieve ten chunks and use two in its answer, and the trace shows both numbers. Access denials are events too.

### Data from the JWT

| Claim | Meaning | Event field |
| --- | --- | --- |
| sub | User (with token exchange) or the agent's service account | subject\_id |
| act.sub | Agent acting on behalf of the user (RFC 8693) | actor\_id |
| azp | Client application in Keycloak | client\_id |
| tenant\_id | Tenant (custom claim) | tenant\_id |
| purpose | Purpose from the grant (custom claim) | purpose |
| sid | User login session | session\_id |
| jti | Token id | token\_id |
| scope | Token permissions | scopes |

The raw token is never stored. retrieval-service builds CallerContext from a token it validated itself (gRPC interceptor + Spring Security JwtDecoder), not from data supplied by the adapter.

```java
public record CallerContext(
        String tenantId,
        String subjectId,
        String actorId,
        String clientId,
        String purpose,
        String sessionId,
        String tokenId,
        Set<String> scopes) {

    public static CallerContext from(Jwt jwt) {
        Map<String, Object> act = jwt.getClaimAsMap("act");
        String scope = jwt.getClaimAsString("scope");
        return new CallerContext(
                jwt.getClaimAsString("tenant_id"),
                jwt.getSubject(),
                act != null ? (String) act.get("sub") : null,
                jwt.getClaimAsString("azp"),
                jwt.getClaimAsString("purpose"),
                jwt.getClaimAsString("sid"),
                jwt.getId(),
                scope == null ? Set.of() : Set.of(scope.split(" ")));
    }
}
```

### Usage event

```java
public enum UsageType { RETRIEVED, CITED, DENIED }

public enum Channel { MCP, REST }

public record UsedChunk(
        String spaceId,
        String documentId,
        String versionId,
        String chunkId,
        int classification,
        int rank,
        float score) {}

public record KnowledgeUsageEvent(
        UUID eventId,
        Instant occurredAt,
        UsageType type,
        String requestId,
        String traceId,
        Channel channel,
        String toolName,
        String grantId,
        String queryHash,
        CallerContext caller,
        List<UsedChunk> chunks) {}
```

```java
@Component
class UsagePublisher {

    private final KafkaTemplate<String, KnowledgeUsageEvent> kafka;

    UsagePublisher(KafkaTemplate<String, KnowledgeUsageEvent> kafka) {
        this.kafka = kafka;
    }

    void publish(KnowledgeUsageEvent event, boolean failClosed) {
        var send = kafka.send("knowledge.usage.v1", event.caller().tenantId(), event);
        if (failClosed) {
            send.orTimeout(2, TimeUnit.SECONDS).join();
        }
    }
}
```

`traceId` comes from Micrometer Tracing, so from a trace record you can jump to the full trace in Grafana Tempo. The event schema is Avro in Apicurio Registry.

### Write guarantees

- Idempotent Kafka producer, `acks=all`, key `tenant_id`.
- Confidential and Restricted spaces run in "no trace, no answer" mode: retrieval waits for the broker acknowledgement and returns a denial on failure.
- Lower classifications write asynchronously, with a metric and an alert on lag.
- usage-trace-service processes each partition on a single thread, so the hash chain is deterministic; the daily final hash of each partition goes to MinIO with Object Lock.
- Inserts into ClickHouse are deduplicated with a token derived from the offset range, so reprocessing a partition does not duplicate rows.

### Storage in ClickHouse

One row per returned chunk, so the question "who used document X" reads only its key range. The `by_subject` projection serves per-person reports.

```sql
CREATE TABLE knowledge_usage
(
    event_id       UUID,
    occurred_at    DateTime64(3, 'UTC'),
    type           LowCardinality(String),
    request_id     String,
    trace_id       String,
    tenant_id      LowCardinality(String),
    subject_id     String,
    actor_id       String,
    client_id      LowCardinality(String),
    purpose        LowCardinality(String),
    channel        LowCardinality(String),
    tool_name      LowCardinality(String),
    grant_id       String,
    query_hash     String,
    space_id       String,
    document_id    String,
    version_id     String,
    chunk_id       String,
    classification UInt8,
    rank           UInt16,
    score          Float32,
    prev_hash      FixedString(64),
    hash           FixedString(64),
    PROJECTION by_subject (SELECT * ORDER BY tenant_id, subject_id, occurred_at)
)
ENGINE = MergeTree
PARTITION BY toYYYYMM(occurred_at)
ORDER BY (tenant_id, document_id, occurred_at)
TTL toDateTime(occurred_at) + INTERVAL 2 YEAR;
```

### Query API (trace-query-service)

| Endpoint | Answers the question |
| --- | --- |
| GET /api/trace/documents/{id}/usage | Who used the document and when, in which version |
| GET /api/trace/agents/{clientId}/usage | What knowledge the agent retrieved and cited |
| GET /api/trace/subjects/{subjectId}/usage | What knowledge was retrieved on behalf of a person (GDPR Art. 15 report) |
| GET /api/trace/requests/{requestId} | Full course of one request with the access decision and a Tempo link |
| GET /api/trace/stats | Aggregates per space, agent and day |

### Privacy of the trace itself

- By default we store a hash of the query, not its content; full content only when a space owner enables it for debugging, with short retention.
- `subject_id` is a Keycloak UUID, not an email; names are resolved at read time for authorized users only.
- Auditors and the DPO see everything, a space owner sees only their own space; every trace query is itself recorded in audit-service.
- Retention (2 years in the example schema) is configured per tenant.

## Recall

A recall is an object with a type, scope, reach and lifecycle, run as a Temporal workflow in recall-service. It can be opened manually by a steward or the DPO, or accepted from a proactive recall proposal. Every state transition is recorded in the audit log.

```mermaid
stateDiagram-v2
  [*] --> OPENED
  OPENED --> IMPACT_COMPUTED: dry run (ComputeImpact)
  IMPACT_COMPUTED --> AWAITING_APPROVAL
  AWAITING_APPROVAL --> CONTAINED: approve
  AWAITING_APPROVAL --> CANCELLED: reject / cancel
  CONTAINED --> NOTIFYING: revocations issued
  NOTIFYING --> REMEDIATING
  REMEDIATING --> CLOSED
  CLOSED --> [*]
  CANCELLED --> [*]
```

Nothing changes before approval: the dry run only computes reach. For a LEAK recall involving personal data, the GDPR notification runs in parallel with containment, because the 72-hour clock starts at the moment the breach is identified.

| Type | When | Default actions |
| --- | --- | --- |
| ERROR | Content is factually wrong | Containment, revocation, notifications, remediation |
| OUTDATED | Version superseded by a materially changed one | Revocation, notifications for CITED and above, remediation |
| LEAK | Personal or confidential data outside the grant scope | Immediate containment, space freeze, GDPR draft |
| UNAUTHORIZED | Access granted by mistake | Grant revocation, revocation at the agent, owner notification |
| POISONED | Content with prompt injection or manipulation | Containment, revocation, review of agent answers |

| Severity | Approved by | Agent ACK deadline (default) |
| --- | --- | --- |
| LOW | Steward | 72 h |
| MEDIUM | Steward | 24 h |
| HIGH | Steward and space owner | 8 h |
| CRITICAL | Steward and DPO | 4 h |

The Java workflow (Temporal SDK) receives human decisions as signals:

```java
@WorkflowInterface
public interface RecallWorkflow {

    @WorkflowMethod
    RecallOutcome run(RecallRequest request);

    @SignalMethod
    void approve(Approval approval);

    @SignalMethod
    void cancel(String reason);

    @QueryMethod
    RecallStatus status();
}
```

### Answer ledger

The retrieval trace says what the model saw; the ledger says what came out of it and who received it. Without the ledger a recall stops at the agent. Owner: answer-ledger-service, which publishes `answer.reported`; usage-trace-service chains the citations from it (ADR 0026).

How it works:

1. After generating an answer, the agent calls the MCP tool `report_answer` or `POST /api/answers`. The Java and Python SDKs do this automatically.
2. The report contains: retrieval `requestIds`, the answer hash, cited `chunkIds`, recipients, deliveries (channel and artifact address, e.g. ticket, email, document) and optionally the question and answer text.
3. The service checks that the retrievals belong to the same agent and user as the token, and that cited chunks are a subset of retrieved ones. A citation outside the retrievals is flagged for review.
4. Metadata goes to PostgreSQL, citation rows go to ClickHouse as CITED events, and the content is encrypted with the tenant key in OpenBao transit with short retention.
5. The service returns a signed receipt (Ed25519, key in OpenBao) with the `answerId`. The agent attaches it to the artifact, e.g. in a ticket footer.
6. When an artifact with such a receipt comes back into Recanta through ingestion, an "answer → document version" edge is created, so recall works transitively.
7. Deliveries can be added later: `POST /api/answers/{id}/deliveries`, e.g. when a user pastes the answer into an email.

Enforcement: a grant can require reporting (`requireAnswerReporting`). Retrievals without a report within the set time lower the agent's compliance score, and above a threshold grant-service suspends the grant.

```java
public record AnswerReport(
        List<String> requestIds,
        String answerHash,
        List<String> citedChunkIds,
        List<Recipient> recipients,
        List<Delivery> deliveries,
        EncryptedPayload content) {}

public record Recipient(String subjectId, RecipientType type) {}

public record Delivery(Channel channel, URI target, Instant deliveredAt) {}

public enum RecipientType { USER, AGENT, EXTERNAL }
```

### Dependency graph and reach

lineage-service answers "who is affected by this document version?" in seconds. The graph needs no separate graph database: high-volume edges live in ClickHouse, and rare ones (artifacts, transitivity) in PostgreSQL with recursive queries.

| Edge | Data source | Store |
| --- | --- | --- |
| Document version → chunk | indexing-service | PostgreSQL |
| Chunk → retrieval (requestId) | usage-trace-service | ClickHouse |
| Retrieval → answer | answer-ledger-service | ClickHouse |
| Answer → delivery (person, channel, artifact) | answer-ledger-service | PostgreSQL |
| Answer → new document version | ingestion-service (receipt in metadata) | PostgreSQL |
| Chunk → data subjects | privacy-service (pseudonym tokens) | PostgreSQL |

The `ComputeImpact(scope)` algorithm:

1. Expand the scope (versions, documents, space, time window, optionally agents) into a list of chunks.
2. Fetch retrievals and citations of those chunks within the time window from ClickHouse.
3. Join answers and deliveries from the ledger.
4. If an answer became a document version, repeat from step 1 for that version (depth limit and cycle detection).
5. Compute aggregates and assign each recipient the highest exposure level.

| Exposure level | Meaning | Typical action |
| --- | --- | --- |
| RETRIEVED | The model saw the fragment, no proof of use | Agent revocation list |
| CITED | Fragment used in an answer | Answer remediation |
| DELIVERED | The answer reached a person | Recipient notification |
| PROPAGATED | The answer went into an artifact or came back as knowledge | Artifact correction, transitive recall |

The result is an `ImpactReport`: an immutable snapshot with a hash, containing the number of agents, users, answers, artifacts and data subjects, plus data categories. The detailed list is paginated. A dry run changes nothing.

```sql
SELECT client_id, subject_id, request_id, max(type = 'CITED') AS cited
FROM knowledge_usage
WHERE tenant_id = {tenant:String}
  AND document_id IN {documents:Array(String)}
  AND chunk_id IN {chunks:Array(String)}
  AND occurred_at BETWEEN {from:DateTime64(3)} AND {to:DateTime64(3)}
GROUP BY client_id, subject_id, request_id;
```

The `document_id` filter uses the table's sort key, so the query reads only the range of documents covered by the recall.

### Containment and the agent revocation list

Once a recall is approved, the knowledge stops being available from the next request, and agents are told to remove it from their caches and memory. Owners: recall-service (containment) and revocation-feed-service (revocation list).

Containment:

1. recall-service publishes `knowledge.recalled` with the versions, chunks, reason and replacement version.
2. catalog-service sets the version status to RECALLED, and indexing-service changes the `status` of the points in Qdrant. The `status = PUBLISHED` filter excludes them immediately, without reindexing.
3. access-decision-service clears its decision cache. retrieval-service additionally checks the set of recalled chunks in Redis before returning results.
4. For a LEAK recall, the steward can freeze the whole space right away (kill switch) until a decision is made.

Revocation list:

- Delivery: pull via `GET /api/revocations?since={cursor}`, the MCP resource `recanta://revocations`, and push via an HMAC-signed webhook to the endpoint from agent-registry, with retries and a dead-letter queue.
- The agent removes the fragments from its cache, long-term memory and own indexes, then acknowledges via `POST /api/revocations/{id}/ack` with the number of removed items.
- A missing ACK before the deadline escalates to the agent owner, then grant-service suspends the grant (`grant.suspended`) until acknowledged. An agent that does not acknowledge a revocation loses access.
- The recall console shows the status of each agent: delivered, acknowledged, suspended.

```json
{
  "revocationId": "rev_01J9Z3",
  "recallId": "rcl_01J9Z1",
  "type": "LEAK",
  "severity": "CRITICAL",
  "documentId": "doc_8f2c",
  "versionIds": ["ver_8f2c_3"],
  "chunkIds": ["chk_8f2c_3_017", "chk_8f2c_3_018"],
  "replacementVersionId": "ver_8f2c_4",
  "issuedAt": "2026-11-23T09:10:00Z",
  "ackDeadline": "2026-11-23T13:10:00Z"
}
```

### Notifications and answer remediation

Recipients learn what was wrong and what is correct now. Nothing goes out without steward approval. Owners: notification-service (in the MVP, email from recall-service) and steward-agent-service.

Notifications:

1. For recipients with DELIVERED and PROPAGATED exposure, recall-service builds a notification from the recall type template: what was wrong, which answer it concerns (date, channel, artifact link) and what is correct now.
2. The steward approves the template and a sample before sending.
3. Channels: email, Slack, Teams; the address is looked up in Keycloak by `subjectId`. For external recipients the system only exports a list for the process owner.
4. The recipient confirms reading (`notification.read`). A missing confirmation triggers a reminder and is included in the recall report.
5. Agent owners receive a separate list of artifacts to correct.

Answer remediation (phase 3):

1. For each CITED answer with stored content, recall-service decrypts the question (only this role has access to the key).
2. steward-agent runs a search on the replacement version in simulation mode with the original caller's permissions (access-decision `simulate`).
3. A local model generates a new answer, and a claim-level comparison classifies it as UNCHANGED, CHANGED or NO\_REPLACEMENT.
4. CHANGED answers go to review in batches with a diff; an approved correction is included in the notification.
5. When the tenant has disabled content storage, remediation is limited to a notification linking to the new document version.

### GDPR breach notification

Applies to LEAK recalls whose scope contains personal data. Recanta prepares the documentation and tracks the deadline; the legal assessment and the decision to notify belong to the DPO. Owner: compliance-report-service (phase 3).

1. When a recall is opened, `awarenessAt` is recorded, i.e. the moment the breach was identified. The 72 hours of Art. 33 run from it; the console shows a countdown and recall-service sends reminders.
2. The draft is built from the `ImpactReport` and the recall timeline: nature of the breach, categories and approximate number of data subjects and records, categories of recipients (agents, internal users, external) and the measures taken with timestamps.
3. The DPO completes the likely consequences and the risk assessment. The system never sends anything to the supervisory authority on its own.
4. If the DPO assesses the risk as high, the system prepares the list of people to inform under Art. 34. Pseudonyms are resolved in OpenBao for the DPO role only.
5. Export to DOCX and PDF plus an evidence package (reach snapshot with hash, trace extract, ACK and read confirmations) goes to the WORM archive.

### Proactive recall after a version change

When a new document version materially changes the content, the system itself proposes a recall of answers based on the old version. A proposal never runs on its own.

1. The `version.published` event with a previous version triggers a semantic chunk diff in steward-agent.
2. The change is classified as cosmetic or material. Hard rules always mark it as material: changes to numbers, dates, amounts, thresholds and words of obligation or prohibition ("must", "must not"). The rest is assessed by a local model with a justification.
3. For a material change, lineage-service computes the reach of the old version within a configurable time window, for CITED and higher levels only.
4. If the reach is not empty, an OUTDATED recall proposal with a ready scope and dry run appears in the review queue. The steward opens the recall with one click or rejects it with a justification.
5. The share of accepted proposals is the quality metric of the change classifier.

## Technology stack

The core is Java 25 LTS and Spring Boot 4.1 with virtual threads enabled. Other languages appear only where Java has no mature equivalent: Python for Presidio and optionally Docling, TypeScript for the frontend.

| Layer | Choice | Why |
| --- | --- | --- |
| Language and framework | Java 25, Spring Boot 4.1, Spring Framework 7 | LTS, virtual threads for an I/O-heavy pipeline, JSpecify null-safety, native API versioning |
| AI in Java | Spring AI 2.0.x, 2.1 for MCP 2026-07-28 | Document ETL pipeline, VectorStore and EmbeddingModel abstractions, built-in MCP server; LangChain4j as an alternative if you prefer its API |
| Build | Gradle 9 (Kotlin DSL), modular monorepo | Shared versions, `platform-commons`, single CI pipeline |
| Contracts | OpenAPI 3.1, AsyncAPI, Avro + Apicurio Registry | Generated clients, event schema compatibility |
| Events | Apache Kafka (Strimzi) | Event fan-out to catalog, audit and indexes, outbox pattern, replay |
| Pipeline orchestration | Temporal (Java SDK) | Per-document workflow with retries, timeouts and waiting for a human decision (signal) |
| Relational database | PostgreSQL 18 (CloudNativePG) | Catalog, grants, reviews; Flyway for migrations |
| Vector database | Qdrant | Payload filtering, sparse vectors for hybrid search, multitenancy, quantization |
| Search, audit and trace | OpenSearch, ClickHouse | BM25 for the catalog, audit log search; ClickHouse for the usage trace (high event volume, time aggregations) |
| Files | MinIO (S3 API) | Raw and processed artifacts, Object Lock (WORM) for the audit archive |
| Cache and limits | Redis (Valkey) | Rate limiting, decision cache, idempotency |
| Identity | Keycloak | OIDC for people, client credentials + token exchange for agents |
| Authorization | OpenFGA + OPA | ReBAC for relationships, Rego for contextual rules |
| Secrets and keys | OpenBao (Vault fork) + External Secrets Operator | Transit engine for pseudonymization and envelope encryption |
| Privacy | Microsoft Presidio + custom Polish recognizers | Ready-made NER + regex with checksum validation (PESEL, NIP, REGON, IBAN) |
| Parsing | Apache Tika, Tesseract, optionally Docling | Tika covers hundreds of formats in the JVM; Docling for PDFs with tables |
| Local models | Ollama (dev), vLLM (prod), Hugging Face TEI | Embeddings and reranker without sending data out |
| Frontend | Angular, TypeScript, Bootstrap, SCSS | Console: catalog, review queue, grants, recalls, audit; simple corporate look with a small color palette |
| Kubernetes | Helm, Argo CD, Istio ambient, cert-manager, KEDA, Kyverno | GitOps, mTLS between services, worker autoscaling on Kafka lag, cluster policies |
| Observability | OpenTelemetry, Prometheus, Grafana, Loki, Tempo | Traces across the whole pipeline and every agent request |
| Testing | JUnit 5, Testcontainers, ArchUnit, Pact, k6 | Tests with real Postgres/Kafka/Qdrant, architecture rules, contracts, load |
| CI/CD | GitHub Actions, Jib, Trivy, Cosign | Images without Dockerfiles, vulnerability scans, signed images |

In the MVP, pgvector replaces Qdrant, the trace and ledger live in partitioned PostgreSQL tables instead of ClickHouse, and Temporal runs only the recall workflow. Ports in the code (VectorStore, UsageStore, LineageStore) let you swap stores without touching the domain. The recall module adds: Ed25519 signatures via OpenBao transit, docx4j for notification exports, Spring Mail, and Slack and Teams webhooks.

## Data model and document lifecycle

The central unit is the document version: all artifacts (text, anonymized version, chunks, vectors) hang off a specific version, so deleting or withdrawing a version cleans up everything downstream in the lineage.

| Entity | Key fields | Owner |
| --- | --- | --- |
| KnowledgeSpace | id, tenant, owner, default classification, anonymization profile, chunking strategy, embedding model, retention | catalog-service |
| Document | id, space, title, source, tags, active version | catalog-service |
| DocumentVersion | id, document, version number, hash, status, classification, created\_by | catalog-service |
| Artifact | version, type (RAW, TEXT, CLEAN, ANONYMIZED), MinIO uri, hash | ingestion / extraction / privacy |
| PiiFinding | version, entity type, offset, confidence, action, pseudonym token | privacy-service |
| ReviewTask | version or grant, required approvers, decisions, due date | review-service |
| Chunk | id, version, position, anonymized text, token count | indexing-service |
| IndexEntry | chunk, Qdrant collection, embedding model, indexing date | indexing-service |
| Agent | id, name, owner, Keycloak client\_id, purposes, status | agent-registry-service |
| Grant | agent, spaces, purpose, max classification, anonymization level, models, validity, limits, status | grant-service |
| AuditEvent | id, time, actor (user/agent), action, resource, decision, previous event hash | audit-service |

Ledger and recall entities:

| Entity | Key fields | Owner |
| --- | --- | --- |
| Answer | id, requestIds, answerHash, client\_id, subject\_id, encrypted content, receipt | answer-ledger-service |
| Delivery | answer, recipient, channel, targetUri, deliveredAt | answer-ledger-service |
| LineageEdge | from (type, id), to (type, id), source, createdAt | lineage-service |
| Recall | id, type, severity, scope, status, awarenessAt, approvers, reason | recall-service |
| ImpactReport | recall, counters, recipient list, hash, createdAt | lineage-service |
| Revocation | id, recall, chunks, replacement version, ackDeadline | revocation-feed-service |
| RevocationAck | revocation, agent, removedCount, ackedAt | revocation-feed-service |
| Notification | recall, recipient, channel, template, status, readAt | notification-service |
| BreachReport | recall, draft version, DPO decision, exports | compliance-report-service |

Document version statuses:

| Status | Set by | Next |
| --- | --- | --- |
| UPLOADED | ingestion-service | EXTRACTED |
| EXTRACTED | extraction-service | CLEANED |
| CLEANED | cleaning-service | PII\_PROCESSED |
| PII\_PROCESSED | privacy-service | IN\_REVIEW or APPROVED |
| IN\_REVIEW | steward in review-service | APPROVED or REJECTED |
| APPROVED | review-service or auto rule | INDEXED |
| INDEXED | indexing-service | PUBLISHED |
| PUBLISHED | catalog-service (active version switch) | ARCHIVED, WITHDRAWN |
| WITHDRAWN / ARCHIVED / PURGED | owner, retention, right to erasure | - |

The additional RECALLED status is set by recall-service. A version in this status is not returned by retrieval but stays in the catalog as evidence, linked to the recall and the replacement version.

Qdrant point payload (search filters work only on these fields):

```json
{
  "tenant_id": "acme",
  "space_id": "spc_product_docs",
  "document_id": "doc_8f2c",
  "version_id": "ver_8f2c_3",
  "chunk_id": "chk_8f2c_3_017",
  "classification": 1,
  "status": "PUBLISHED",
  "anonymization": "PSEUDONYMIZED",
  "embedding_model": "bge-m3",
  "lang": "pl"
}
```

## Security, privacy and GDPR

The biggest risks are personal data leaking to an external LLM and an agent that sees more than it should. Each mechanism below addresses one of them.

- **Encryption**: TLS at the edge, mTLS between services (Istio ambient), encryption at rest in PostgreSQL, MinIO and Qdrant; keys in OpenBao.
- **Reversible pseudonymization**: the pseudonym token is an HMAC of the value in OpenBao transit; the token -> value mapping is stored separately and available only to a role with re-identification permission (audited).
- **Minimization**: only the anonymized version goes into the index; the original stays in MinIO with shorter retention and steward-only access.
- **Model routing**: Restricted goes only to local models (vLLM/Ollama), enforced in OPA and in model-gateway, not just in client configuration.
- **Prompt injection from documents**: content returned to an agent is wrapped as data with a citation; privacy-service additionally flags suspicious fragments (instructions aimed at the model) for review.
- **Right to erasure (Art. 17)**: a person is found by pseudonym across all spaces, a Temporal workflow removes them from artifacts, chunks and Qdrant points, and a report goes to the DPO.
- **Retention**: per-space policy; a scheduled job archives and deletes, and deletion is itself an audit event.
- **Immutable audit**: every event contains the hash of the previous one, daily batches go to MinIO with Object Lock; tampering breaks the chain.
- **Supply chain**: images built by Jib, scanned by Trivy, signed with Cosign; Kyverno admits only signed images to the cluster.
- **Multitenancy**: `tenant_id` in every token, row and vector point; Row Level Security in PostgreSQL as a second line of defense.

The recall module adds its own safeguards:

- Storing question and answer content in the ledger is off by default. When enabled, it is encrypted per tenant, has a retention period and is accessible only to recall-service and the DPO; every decryption is audited.
- Revocation webhooks are HMAC-signed with secret rotation, and agent endpoints are allow-listed (egress NetworkPolicy).
- Opening a LEAK or CRITICAL recall requires two people (steward and DPO), and cancelling requires a justification.
- Reach snapshots and recall decisions are immutable (hash, WORM), because they are evidence for the supervisory authority.

## Kubernetes deployment

The cluster is managed with GitOps: Argo CD syncs the `deploy/` repo with Helm charts and per-environment values (dev, staging, prod). Stateful components are run by operators, not hand-written StatefulSets.

| Namespace | Contents | Notes |
| --- | --- | --- |
| recanta-edge | api-gateway, console (nginx with Angular build) | Gateway API, cert-manager |
| recanta-curation | ingestion, extraction, cleaning, privacy (+ Presidio), indexing, catalog, review, steward-agent | Workers scaled by KEDA on Kafka lag |
| recanta-access | mcp-server, knowledge-api, retrieval, model-gateway | Highest SLO, min. 2 replicas, traffic only from recanta-edge |
| recanta-control | access-decision, grant, agent-registry | gRPC, HPA on latency |
| recanta-trace | usage-trace, answer-ledger, trace-query, audit | Append-only writes, PodDisruptionBudget |
| recanta-recall | lineage, recall, revocation-feed, notification, compliance-report | Temporal workers; egress only to SMTP and agent webhooks |
| recanta-ai | vLLM, TEI (embeddings, reranker) | GPU nodes with taints |
| recanta-data | CloudNativePG, Strimzi Kafka, Qdrant, OpenSearch, ClickHouse, MinIO, Redis, Temporal | Operators, backups to S3 |
| recanta-security | Keycloak, OpenFGA, OPA, OpenBao, External Secrets | Access only from selected namespaces |
| observability | OTel Collector, Prometheus, Grafana, Loki, Tempo | SLO and recall dashboards |

Rules:

- Every service has liveness/readiness from Spring Boot Actuator, graceful shutdown and resource limits.
- NetworkPolicy deny-all by default, then explicit allows; Istio AuthorizationPolicy checks service identity.
- Configuration through ConfigMap + External Secrets, no secrets in the repo.
- Schema migrations (Flyway) as an init container or a Job before rollout.

Locally: k3d or kind + Tilt for hot reload, or a `lite` profile in Docker Compose (PostgreSQL with pgvector, Kafka in KRaft mode, Keycloak, OpenFGA, MinIO, Ollama). On a Wyse 5070 (J4105 without AVX) some AI images may not start or run very slowly, so it is better to keep only the `lite` profile there, with embeddings computed on a laptop or via an API.

## Roadmap

The MVP has to prove one thing: from marking a version as wrong to the list of people who received answers based on it takes minutes, and further use is blocked. Everything else is scaling and automating that loop.

1. **Phase 0 - foundation**: `recanta` monorepo, `platform-commons`, k3d + Argo CD, Keycloak, CI with Testcontainers.
   - Done when: an empty service goes commit -> image -> cluster with a trace in Grafana.
2. **Phase 1 - MVP (10 services)**: curation (ingest with Tika, Presidio with Polish rules, review in catalog), pgvector, mcp-server with `search_knowledge` and `report_answer`, grants in OpenFGA, trace and ledger in PostgreSQL, `ComputeImpact` without transitivity, ERROR, OUTDATED and LEAK recalls with containment, email notifications and a pull-mode revocation list.
   - Done when: in a demo an agent answers based on a document, the steward opens a recall, the dry run shows the recipients, the next request no longer returns the recalled knowledge, and recipients get an email.
3. **Phase 2 - enforcement and scale**: full Kafka and Temporal, Qdrant, ClickHouse, service extraction, revocation webhooks with ACK and grant suspension, Slack and Teams, MCP 2026-07-28, knowledge-api, transitive recall.
   - Done when: an agent without ACK loses access automatically, and Restricted cannot be sent to an external model by any path (negative test in CI).
4. **Phase 3 - automation and compliance**: steward-agent (answer remediation, proactive recall), compliance-report (Art. 33 and 34), multitenancy with RLS, connectors.
   - Done when: for a LEAK recall the notification draft is ready in under an hour from opening (target to verify in a pilot).

## Risks and open decisions

| Risk or decision | Impact | Proposal |
| --- | --- | --- |
| Agents do not report answers | Reach stops at the agent | SDK reports automatically; `requireAnswerReporting` in the grant; agent compliance score |
| Storing question and answer content | New set of personal data | Hashes only by default; content encrypted per tenant with short retention; access only for recall and the DPO |
| External agents do not remove from memory | Ineffective revocation | ACK with declaration, grant suspension, revocation list support required in contracts |
| False alarms from proactive recall | Steward fatigue | Hard rules plus a threshold, CITED and higher only, acceptance metric |
| Big players add recall | Loss of differentiator | Fast entry into the on-prem EU niche, open-source core, integration via MCP |
| 24 services for one person | Slow pace | MVP with 10 services, modules extracted later thanks to ports |
| Legal assessment under Art. 33 and 34 | Liability | System prepares documentation, the DPO decides; consult a lawyer before selling |

### Validation plan

- [ ] 5-10 interviews with DPOs and compliance people at companies using AI assistants. Key question: "If your assistant served a document with an error or with personal data for 3 weeks, how long would it take you to find out who received it and what they did with it?"
- [ ] Check whether they keep any record of AI answers and how long their last such investigation took.
- [ ] After phase 1, show the recall demo to the same people.
- [ ] Criterion for continuing as a product: at least 3 companies want a pilot. If not, the project stays a portfolio project.
