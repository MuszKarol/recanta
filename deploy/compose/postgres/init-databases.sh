#!/bin/sh
# Creates one database per service on first start of the volume.
set -eu
for db in catalog ingestion extraction cleaning steward privacy retrieval vectors trace ledger tracequery lineage recall agents grants access audit reviews revocations notifications compliance keycloak openfga; do
  psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d postgres -tc "SELECT 1 FROM pg_database WHERE datname = '$db'" \
    | grep -q 1 || psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d postgres -c "CREATE DATABASE $db"
done
psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d vectors -c "CREATE EXTENSION IF NOT EXISTS vector"
