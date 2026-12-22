#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."
./gradlew test assembleRelease bundleStoreRelease --no-daemon
bash scripts/test-artifacts.sh
