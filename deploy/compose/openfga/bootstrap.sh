#!/bin/sh
# Creates the "recanta" store once, writes the current model and hands both ids to the services.
set -eu
api="${OPENFGA_API_URL:-http://openfga:8080}"
out=/bootstrap/openfga.properties

field() {
  grep -o "\"$1\":\"[^\"]*\"" | head -n 1 | cut -d '"' -f 4
}

store=$(curl -fsS "$api/stores?name=recanta" | field id)
if [ -z "$store" ]; then
  store=$(curl -fsS -X POST "$api/stores" -H 'Content-Type: application/json' -d '{"name":"recanta"}' | field id)
fi
model=$(curl -fsS -X POST "$api/stores/$store/authorization-models" \
  -H 'Content-Type: application/json' -d @/model/model.json | field authorization_model_id)

printf 'OPENFGA_STORE_ID=%s\nOPENFGA_MODEL_ID=%s\n' "$store" "$model" > "$out.tmp"
mv "$out.tmp" "$out"
echo "OpenFGA store $store, model $model"
