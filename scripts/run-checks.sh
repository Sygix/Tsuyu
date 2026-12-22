#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."
case "$1" in
  code)
    ./gradlew test --no-daemon
    ;;
  full)
    ./gradlew test assembleRelease bundleStoreRelease --no-daemon
    bash scripts/test-artifacts.sh
    ;;
  *)
    echo "Unknown scope: $1" >&2
    exit 1
    ;;
esac
