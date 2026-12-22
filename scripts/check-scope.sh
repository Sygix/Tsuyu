#!/usr/bin/env bash
set -euo pipefail

scope_of() {
  local path scope=''
  while IFS= read -r -d '' path; do
    case "$path" in
      docs/* | openspec/* | .github/ISSUE_TEMPLATE/* | .github/assets/* | .github/pull_request_template.md) ;;
      */AndroidManifest.xml) scope=full ;;
      */src/main/* | */src/standalone/* | */src/test/* | */src/testStandalone/* | */src/testStore/*) [ "$scope" = full ] || scope=code ;;
      */*) scope=full ;;
      *.md) ;;
      *) scope=full ;;
    esac
    scope=${scope:-docs}
  done
  echo "${scope:-full}"
}

git diff -z --name-only --no-renames "$1...${2:-HEAD}" | scope_of
