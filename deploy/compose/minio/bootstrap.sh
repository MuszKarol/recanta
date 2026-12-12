#!/bin/sh
# Creates the buckets. Trace anchors, the audit archive and breach report exports are WORM; GOVERNANCE mode keeps them removable by an
# admin locally, shared environments use COMPLIANCE.
set -eu
mc alias set local http://minio:9000 "$MINIO_ROOT_USER" "$MINIO_ROOT_PASSWORD"
# recanta-share stands in for a team file share that the localshare connector mirrors.
for bucket in recanta-raw recanta-text recanta-clean recanta-anonymized recanta-share; do
  mc mb --ignore-existing "local/$bucket"
done
mc mb --ignore-existing --with-lock local/recanta-trace-anchors
mc retention set --default GOVERNANCE 7d local/recanta-trace-anchors
mc mb --ignore-existing --with-lock local/recanta-audit-archive
mc retention set --default GOVERNANCE 30d local/recanta-audit-archive
mc mb --ignore-existing --with-lock local/recanta-breach-reports
mc retention set --default GOVERNANCE 30d local/recanta-breach-reports
