#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."

store_only_filters() {
  local directory file class
  for directory in */src/testStore; do
    echo ":${directory%%/*}:testStoreDebugUnitTest"
    while IFS= read -r file; do
      class=${file#"$directory"/*/}
      class=${class%.kt}
      printf '%s\n' --tests "${class//\//.}"
    done < <(find "$directory" -name '*.kt' | sort)
  done
}

case "$1" in
  code)
    mapfile -t filters < <(store_only_filters)
    ./gradlew test "${filters[@]}" --no-daemon
    ;;
  tests)
    ./gradlew test --no-daemon
    ;;
  packages)
    ./gradlew assembleRelease bundleStoreRelease --no-daemon
    bash scripts/test-artifacts.sh
    ;;
  full)
    ./gradlew test assembleRelease bundleStoreRelease --no-daemon
    bash scripts/test-artifacts.sh
    ;;
  *)
    echo "Unknown checks: $1" >&2
    exit 1
    ;;
esac
