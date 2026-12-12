# Local stack (Docker Compose)

| Profile | Contents |
| --- | --- |
| `lite` | PostgreSQL with pgvector, Kafka (KRaft), Keycloak, OpenFGA, OPA, MinIO, Valkey, Temporal, Mailpit |
| `app` | The Recanta services behind the gateway, and the console |
| `ai` | Ollama with the `bge-m3` embedding model |
| `tools` | Temporal UI |

## Run

```bash
cp .env.example .env          # replace every change-me
./gradlew jibDockerBuild      # service images, only for the app profile (run from the repo root)
docker compose --profile lite --profile app --profile ai up -d
```

With only `lite`, run the services from the IDE or `./gradlew :<service>:bootRun`: their defaults point to these ports. On machines without AVX (such as a Wyse 5070) skip `ai` and set `OLLAMA_URL` to Ollama on another machine.

| URL | What |
| --- | --- |
| http://localhost:4200 | Console (users `anna` steward, `dana` DPO, `adam` auditor; password `DEMO_PASSWORD`) |
| http://localhost:8080 | API gateway, MCP at `/mcp` |
| http://localhost:8081 | Keycloak (admin / `KEYCLOAK_ADMIN_PASSWORD`) |
| http://localhost:8025 | Mailpit, recall notifications |
| http://localhost:9001 | MinIO console |

The demo agent `support-bot` gets tokens with the client credentials grant and `SUPPORT_BOT_SECRET`; they carry the purpose `support`. It needs a grant for that purpose on a space (console, Grants) before search returns anything.

## Notes

- Keycloak issues tokens with `iss` `http://localhost:8081`; containers fetch keys and tokens from `keycloak:8081` (`KC_HOSTNAME_BACKCHANNEL_DYNAMIC`, `JWK_SET_URI`).
- `tenant_id` is a fixed claim (`acme`), scopes are limited by realm role (steward, dpo, auditor).
- `openfga-bootstrap` creates the store, writes `contracts/openfga/model.json` and passes the ids to the services through a shared volume. After changing `model.fga`, regenerate the JSON with `node contracts/openfga/model-json.mjs --write`.
- OPA serves `policy/` from the working tree; restart `opa` after editing the Rego.
- The trace anchor bucket uses object lock in GOVERNANCE mode for 7 days; shared environments use COMPLIANCE.
- Services connect to PostgreSQL as `recanta_app`, which owns their databases and is no superuser, so row level security isolates tenants (ADR 0031). On a volume created before this role existed, set `APP_DB_PASSWORD` and run `docker compose exec postgres sh /docker-entrypoint-initdb.d/10-databases.sh` once.
- The `localshare` connection mirrors the MinIO bucket `recanta-share` for tenant `acme`: add a source under Connectors in the console, then drop files into the bucket. On an existing volume, rerun `minio-bootstrap` to create the bucket.
- `docker compose down -v` removes all data.
