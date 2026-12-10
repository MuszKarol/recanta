#!/bin/sh
# Renders the runtime config from environment variables before nginx starts.
set -eu
mkdir -p /tmp/recanta
envsubst '${API_URL} ${OIDC_ISSUER} ${OIDC_CLIENT_ID} ${OIDC_SCOPE}' \
  < /etc/recanta/config.json.template > /tmp/recanta/config.json
