# 0016. Deployment with one service chart, Argo CD and a Compose stack

- Status: accepted
- Date: 2026-12-10

## Context

The architecture calls for GitOps with Argo CD, Helm charts with per-environment values, operators for stateful components and a `lite` Docker Compose profile for small machines. All services are Spring Boot apps with the same runtime contract (port 8080, Actuator probes, environment configuration), and the console is an nginx image with the same contract except for its probe path.

## Decision

- One generic chart, `deploy/helm/recanta-service`, deploys any service or the console: Deployment, Service, ConfigMap, ExternalSecrets, NetworkPolicy, HPA or KEDA, PDB, ServiceMonitor and an optional Gateway API route. Services differ only in values.
- Values are layered: `deploy/services/<service>.yaml` (namespace, image, wiring that does not change), then `deploy/environments/<env>/common.yaml`, then an optional `deploy/environments/<env>/<service>.yaml`.
- One Argo CD ApplicationSet per environment generates an Application for each file in `deploy/services`. Dev follows `main` with automated sync; prod follows `release` and syncs by hand.
- Secrets come from OpenBao through External Secrets; the repository holds only key paths.
- Services validate tokens against the public issuer but fetch keys and tokens from Keycloak inside the cluster (`jwk-set-uri`, `OIDC_TOKEN_URI`).
- Every namespace denies traffic by default; each chart allows its callers, its dependencies, DNS, the observability namespace and, under Istio ambient, HBONE and probe traffic.
- Flyway still runs at service startup, guarded by its database lock. A pre-sync Job is added when a migration is too slow for the startup probe.
- Stateful components (CloudNativePG, Strimzi, Keycloak, OpenFGA, Temporal, MinIO, Valkey) are installed by the platform team with their operators; their service names are the contract in `common.yaml`.
- The Compose stack mirrors the same contract with the `lite` (infrastructure), `app` (services and console), `ai` (Ollama) and `tools` profiles, and bootstraps Keycloak, OpenFGA and MinIO on start.

## Consequences

- Adding a service is one values file; the ApplicationSet picks it up.
- A chart change rolls out to every service at once, so CI renders every service with each environment and validates the manifests.
- Running migrations inside the service ties schema changes to the rollout; long migrations need the Job described above.
