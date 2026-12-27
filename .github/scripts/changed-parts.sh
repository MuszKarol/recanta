#!/usr/bin/env bash
# Prints <part>=true or false for every part of the repository that CI checks on its own.
# Everything counts as changed when CI is started by hand or when the pipeline itself changes.
set -euo pipefail

all=false
files=
if [ "${GITHUB_EVENT_NAME:?}" = pull_request ]; then
  files=$(git -c core.quotePath=false diff --name-only --no-renames HEAD^1 HEAD)
  if grep -q '^\.github/' <<< "$files"; then all=true; fi
else
  all=true
fi

part() {
  if $all || grep -qE "$2" <<< "$files"; then echo "$1=true"; else echo "$1=false"; fi
}

# Java tests also read policy/ and deploy/.
part backend '^(services|platform-commons|contracts|sdk/java|build-logic|gradle|policy|deploy)/|^(gradlew|gradle\.properties|[^/]+\.gradle\.kts)$'
part console '^console/'
part python '^sdk/python/'
part policy '^policy/'
part deploy '^(deploy|contracts/openfga)/'
