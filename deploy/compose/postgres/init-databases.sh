#!/bin/sh
# Creates one database per service. Services connect as recanta_app, which owns their databases and is no
# superuser, so row level security applies to it. Safe to run again on an existing volume:
#   docker compose exec postgres sh /docker-entrypoint-initdb.d/10-databases.sh
set -eu
APP_ROLE=recanta_app
SERVICE_DBS="catalog ingestion extraction cleaning steward privacy retrieval vectors trace ledger tracequery lineage recall agents grants access audit reviews revocations notifications compliance models"
INFRA_DBS="keycloak openfga"

# Takes the database first; sh has no local variables, so it must not reuse the loop's $db.
admin() {
  target_db=$1; shift
  psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$target_db" -tA "$@"
}

if [ -z "$(admin postgres -c "SELECT 1 FROM pg_roles WHERE rolname = '$APP_ROLE'")" ]; then
  admin postgres -v pw="$APP_DB_PASSWORD" <<SQL
CREATE ROLE $APP_ROLE LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS PASSWORD :'pw';
SQL
fi

for db in $INFRA_DBS; do
  [ -n "$(admin postgres -c "SELECT 1 FROM pg_database WHERE datname = '$db'")" ] \
    || admin postgres -c "CREATE DATABASE $db"
done

for db in $SERVICE_DBS; do
  if [ -z "$(admin postgres -c "SELECT 1 FROM pg_database WHERE datname = '$db'")" ]; then
    admin postgres -c "CREATE DATABASE $db OWNER $APP_ROLE"
  fi
  admin postgres -c "ALTER DATABASE $db OWNER TO $APP_ROLE"
  # Volumes from before the role existed: hand over what earlier migrations created.
  admin "$db" <<SQL
ALTER SCHEMA public OWNER TO $APP_ROLE;
DO \$\$
DECLARE o record;
BEGIN
    FOR o IN
        SELECT c.oid::regclass AS name, c.relkind FROM pg_class c
        WHERE c.relnamespace = 'public'::regnamespace AND c.relkind IN ('r', 'p', 'v', 'm', 'S')
          AND pg_get_userbyid(c.relowner) <> '$APP_ROLE'
          AND NOT EXISTS (SELECT 1 FROM pg_depend d WHERE d.objid = c.oid AND d.deptype IN ('e', 'a', 'i'))
    LOOP
        EXECUTE format('ALTER %s %s OWNER TO $APP_ROLE',
            CASE o.relkind WHEN 'S' THEN 'SEQUENCE' WHEN 'v' THEN 'VIEW' WHEN 'm' THEN 'MATERIALIZED VIEW'
                ELSE 'TABLE' END, o.name);
    END LOOP;
END
\$\$;
SQL
done
admin vectors -c "CREATE EXTENSION IF NOT EXISTS vector"
