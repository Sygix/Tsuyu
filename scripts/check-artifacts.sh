#!/usr/bin/env bash
set -euo pipefail

root=$(cd "$(dirname "$0")/.." && pwd)
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:?ANDROID_HOME or ANDROID_SDK_ROOT is required}}
tools="$sdk/build-tools/37.0.0"
aapt2="$tools/aapt2"
updater='Lfr/sygix/tsuyu/(update/|server/UpdateInstaller;)|api\.github\.com/repos/[^/]+/[^/]+/releases'
server='Lfr/sygix/tsuyu/server/ServerMain;'

fail() { echo "Artifact check failed: $*" >&2; exit 1; }
[ -x "$aapt2" ] || fail "aapt2 not found at $aapt2"
count() { grep -cE "$1" || true; }
identity() { "$aapt2" dump badging "$1" | sed -n "s/^package: \(name='[^']*' versionCode='[^']*' versionName='[^']*'\).*/\1/p"; }
manifest() { "$aapt2" dump xmltree --file AndroidManifest.xml "$1"; }

name=$(sed -n 's/^versionName=//p' "$root/version.properties")
code=$(sed -n 's/^versionCode=//p' "$root/version.properties")
expected="name='fr.sygix.tsuyu' versionCode='$code' versionName='$name'"

check_identity() {
  local actual
  actual=$(identity "$1")
  [ "$actual" = "$expected" ] || fail "$2 has package or version '$actual'; expected '$expected'"
}

check_store() {
  local artifact=$1 manifest_archive=$2 dex_pattern=$3
  local manifest_updater code_updater server_entries
  manifest_updater=$(manifest "$manifest_archive" | count 'fr\.sygix\.tsuyu\.update\.')
  [ "$manifest_updater" -eq 0 ] || fail "$artifact declares updater components"
  code_updater=$(unzip -p "$artifact" "$dex_pattern" | strings -n 8 | count "$updater")
  [ "$code_updater" -eq 0 ] || fail "$artifact contains updater code"
  server_entries=$(unzip -p "$artifact" "$dex_pattern" | strings -n 8 | count "$server")
  [ "$server_entries" -gt 0 ] || fail "$artifact lacks the server entry point"
}

check_bundle() (
  local bundle=$1 temp
  temp=$(mktemp -d)
  trap 'rm -f "$temp/AndroidManifest.xml" "$temp/manifest.zip"; rmdir "$temp"' EXIT
  unzip -p "$bundle" base/manifest/AndroidManifest.xml > "$temp/AndroidManifest.xml"
  zip -jq "$temp/manifest.zip" "$temp/AndroidManifest.xml"
  check_identity "$temp/manifest.zip" "$bundle"
  check_store "$bundle" "$temp/manifest.zip" 'base/dex/classes*.dex'
)

check_apks() {
  local standalone=$1 store=$2 standalone_manifest standalone_code
  check_identity "$standalone" "$standalone"
  check_identity "$store" "$store"
  standalone_manifest=$(manifest "$standalone" | count 'fr\.sygix\.tsuyu\.update\.UpdateActivity')
  standalone_code=$(unzip -p "$standalone" 'classes*.dex' | strings -n 8 | count "$updater")
  [ "$standalone_manifest" -gt 0 ] || fail "$standalone does not declare the updater"
  [ "$standalone_code" -gt 0 ] || fail "$standalone does not contain the updater"
  check_store "$store" "$store" 'classes*.dex'
}

case "$1" in
  --bundle-only)
    check_bundle "$2"
    ;;
  --signed-bundle)
    if verification=$(jarsigner -J-Duser.language=en -J-Duser.country=US -verify -strict -keystore "$3" -storepass:env TSUYU_STORE_PASSWORD "$2" "$4"); then
      grep -Fxq 'jar verified.' <<< "$verification" || fail "$2 has no verified upload signature"
    else
      printf '%s\n' "$verification" >&2
      fail "$2 is not fully signed by the upload key"
    fi
    check_bundle "$2"
    ;;
  --signed-apks)
    certificate=$(tr -d '[:space:]' < "$2")
    [[ "$certificate" =~ ^[0-9a-f]{64}$ ]] || fail "Invalid expected APK certificate fingerprint"
    for apk in "$3" "$4"; do
      signer=$("$tools/apksigner" verify --print-certs "$apk" |
        sed -En 's/^(Signer #[0-9]+|V[0-9.]+ Signer:) certificate SHA-256 digest: ([[:xdigit:]]{64})$/\2/p' |
        sort -u)
      [ "$signer" = "$certificate" ] || fail "$apk is not signed with the expected APK key"
    done
    check_apks "$3" "$4"
    ;;
  *)
    check_apks "$1" "$2"
    if [ -n "${3:-}" ]; then check_bundle "$3"; fi
    ;;
esac
echo "Artifact check passed"
