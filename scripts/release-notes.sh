#!/usr/bin/env bash
# Prints the changelog section of a release tag. Fails when the repository is not ready for that version.
set -euo pipefail
cd "$(dirname "$0")/.."

tag=${1:?usage: scripts/release-notes.sh vX.Y.Z}
if [[ ! $tag =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
  echo "Not a release tag: $tag" >&2
  exit 1
fi
version=${tag#v}

prod=$(sed -n 's/^  tag: *//p' deploy/environments/prod/common.yaml)
if [ "$prod" != "$version" ]; then
  echo "deploy/environments/prod/common.yaml has image tag $prod, not $version" >&2
  exit 1
fi

notes=$(awk -v heading="## [$version]" '
  index($0, "## [") == 1 { inside = index($0, heading) == 1; next }
  /^\[[^]]+\]: / { next }
  inside { print }' CHANGELOG.md)
if [ -z "${notes//[[:space:]]/}" ]; then
  echo "CHANGELOG.md has no entries under ## [$version]" >&2
  exit 1
fi
printf '%s\n' "$notes" | sed '/./,$!d'
