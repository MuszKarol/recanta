# 0031. PostgreSQL row level security isolates tenants

- Status: accepted
- Date: 2026-12-11

## Context

Every token, row and vector point carries `tenant_id`, and every query filters on it. The architecture asks for row level security in PostgreSQL as a second line of defense, so a query that forgets the filter cannot read or write another tenant's rows. The services share platform-commons, connect with one pooled data source each, and handle work from HTTP requests, Kafka listeners, schedulers and Temporal activities.

## Decision

- A Flyway callback, `db/commons/afterMigrate.sql`, runs after every migration in every service. Each table in the service schema with a `tenant_id` column gets row level security, `FORCE ROW LEVEL SECURITY` (services connect as the table owner) and one policy, `tenant_isolation`, for reads and writes: `tenant_id` must equal the session setting `recanta.tenant_id`, unless that setting is empty. Tables that are already covered are not touched, so a restart takes no locks; new tables are covered by the migrate that creates them. Child tables without `tenant_id` are reached through their parent.
- platform-commons binds a tenant per thread (`TenantScope`): from the `tenant_id` claim of the caller's token in a servlet filter after Spring Security, and from the `tenantId` of the event envelope in a Kafka `RecordInterceptor`. Every `DataSource` bean is wrapped in `TenantAwareDataSource`, which sets `recanta.tenant_id` on each checkout, to the bound tenant or to an empty value, so a pooled connection never keeps the previous tenant. retrieval-service and trace-query-service wrap their hand-built read-only pools the same way.
- No tenant bound means work across tenants: outbox relays, schedulers, workflow activities, migrations and public links such as notification read receipts. Request and event handling, where a missing filter would leak data, always runs with a tenant.
- Superusers and `BYPASSRLS` roles skip every policy. In Docker Compose the services now connect as `recanta_app`, which owns their databases and is neither; the init script creates it and hands over objects on volumes created before it existed. In Kubernetes each service's database user must likewise be a plain owner role.
- `recanta.tenancy.row-security=false` turns the binding off for a service.

## Consequences

- A forgotten `tenant_id` filter in a request or listener returns nothing from other tenants, and a write with another tenant's id fails with a policy violation.
- Every connection checkout costs one extra `set_config` round trip.
- Work on behalf of a tenant outside a request or listener, such as a scheduled job, must bind it with `TenantScope.bind` to get the same protection.
- The integration tests of individual services connect as the Testcontainers superuser and therefore do not exercise the policies; platform-commons tests them against a non-superuser owner.
- An empty setting means system access by design, so the policies do not protect against code that runs without a bound tenant; they are a second line, not the first.
