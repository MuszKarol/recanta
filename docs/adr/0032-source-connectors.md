# 0032. ingestion-service mirrors source systems through connectors

- Status: accepted
- Date: 2026-12-12

## Context

The architecture gives ingestion-service "upload, connectors, file versioning" and lists connectors for phase 3. Teams keep knowledge in file shares and wikis; uploading each change by hand means the knowledge base drifts from the source. A connector must not open a new way around the curation pipeline, the editor role on a space or the audit trail, and it must not let users make the service call arbitrary hosts with stored credentials.

## Decision

- Connections are operator configuration (`recanta.connectors.connections`): kind, endpoint, credentials and the tenants allowed to use them. In Kubernetes the whole map comes from one external secret as `SPRING_APPLICATION_JSON`. A user never enters a URL or a secret.
- A source belongs to a space and names a connection plus a scope inside it: a key prefix for S3 (limited to the connection's bucket), a space key for Confluence Cloud (REST API v2, pages in storage format wrapped as HTML). Creating, changing and listing sources requires the editor role on the space.
- Sync runs on a schedule in ingestion-service. A replica claims due sources with `FOR UPDATE SKIP LOCKED` and a lease column, so several replicas can run it and a crashed run is retried once the lease expires. Spring Batch, named in the stack table, is not used: one sync is a loop over a listing and does not need chunked jobs.
- Each remote item is fetched only when its fingerprint changes (S3 ETag, Confluence version number) and goes through `UploadService` acting as the source owner: a new item becomes a document, a changed one a new version, identical content is a no-op. The upload event, pipeline and review queue are the same as for a manual upload, and the audit entry carries `origin=connector:<source>`.
- If the owner loses the editor role, the run stops and the source is disabled with the reason; an editor who resumes it becomes the owner. A connection withdrawn from the tenant also disables its sources.
- Unsupported, empty and oversized items are skipped until they change. Fetch errors are retried on the next run. Items that disappear from the source are marked REMOVED and audited as `connector.item.removed` with decision FLAGGED; nothing is deleted or recalled automatically.
- Every run is stored with counts and up to 20 item failures; `/api/connectors/{id}/runs` and the console page show them.

## Consequences

- Retiring knowledge stays a recall decision for a person, at the cost of mirrored documents outliving their source until someone acts on the flag.
- A listing longer than `max-items-per-run` (500) is synced in part and removal detection is skipped for that run.
- Confluence pagination links are followed only on the configured host, and redirects are not followed, so a response cannot send the credentials elsewhere.
- Further connectors (SharePoint, Google Drive) implement `SourceConnector` and add a connection kind; the sync and the API do not change.
- Connector egress needs public HTTPS from ingestion-service, which the network policy now allows outside private ranges.
