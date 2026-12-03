#!/usr/bin/env bash
set -euo pipefail

root=$(cd "$(dirname "$0")/.." && pwd)
fail() { echo "::error::$*"; exit 1; }
normalize() { tr -d ':[:space:]' | tr 'A-F' 'a-f'; }

for name in TSUYU_KEYSTORE_BASE64 TSUYU_STORE_PASSWORD TSUYU_KEY_ALIAS TSUYU_KEY_PASSWORD; do
  [ -n "${!name:-}" ] || fail "Signing input $name is missing"
done

release_cert=$(normalize < "$root/.github/signing/release-certificate.sha256")
[[ "$release_cert" =~ ^[0-9a-f]{64}$ ]] || fail "Invalid release certificate fingerprint"
expected=$release_cert
if [ "$1" = play ]; then
  expected=$(printf '%s' "${TSUYU_UPLOAD_CERT_SHA256:-}" | normalize)
  [[ "$expected" =~ ^[0-9a-f]{64}$ ]] || fail "Missing or invalid TSUYU_UPLOAD_CERT_SHA256"
  [ "$expected" != "$release_cert" ] || fail "The upload certificate must differ from the release certificate"
fi

umask 077
printf '%s' "$TSUYU_KEYSTORE_BASE64" | base64 -d > "$TSUYU_STORE_FILE"
actual=$(keytool -exportcert -keystore "$TSUYU_STORE_FILE" -storepass:env TSUYU_STORE_PASSWORD \
  -alias "$TSUYU_KEY_ALIAS" | sha256sum | cut -d' ' -f1)
[ "$actual" = "$expected" ] || fail "The keystore does not hold the expected $1 certificate"
