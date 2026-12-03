#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."
check=scripts/check-artifacts.sh
version=$(sed -n 's/^versionName=//p' version.properties)
standalone="app/build/outputs/apk/standalone/release/tsuyu-$version-standalone-release-unsigned.apk"
store="app/build/outputs/apk/store/release/tsuyu-$version-store-release-unsigned.apk"
bundle="app/build/outputs/bundle/storeRelease/tsuyu-$version-store-release.aab"
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:?ANDROID_HOME or ANDROID_SDK_ROOT is required}}
apksigner="$sdk/build-tools/37.0.0/apksigner"
[ -x "$apksigner" ]
temp=$(mktemp -d)
trap 'rm -rf -- "$temp"' EXIT

reject() {
  local description=$1
  shift
  if "$@"; then
    echo "::error::$description was accepted"
    exit 1
  fi
}

"$check" "$standalone" "$store"
"$check" --bundle-only "$bundle"
reject 'An APK as a bundle' "$check" --bundle-only "$store"
reject 'Swapped APKs' "$check" "$store" "$standalone"
reject 'A standalone APK as store' "$check" "$standalone" "$standalone"

cp "$store" "$temp/no-dex.apk"
zip -qd "$temp/no-dex.apk" 'classes*.dex'
reject 'A store APK without DEX' "$check" "$standalone" "$temp/no-dex.apk"
cp "$temp/no-dex.apk" "$temp/hybrid.apk"
unzip -qd "$temp" "$standalone" 'classes*.dex'
(cd "$temp" && zip -q hybrid.apk classes*.dex)
reject 'A store APK with updater code' "$check" "$standalone" "$temp/hybrid.apk"

mkdir "$temp/scripts"
cp "$check" "$temp/scripts/"
sed 's/^versionCode=.*/versionCode=0/' version.properties > "$temp/version.properties"
reject 'A bundle with the wrong version' "$temp/scripts/check-artifacts.sh" --bundle-only "$bundle"

for apk in "$standalone" "$store"; do
  reject "A signed keyless APK ($apk)" "$apksigner" verify "$apk"
done
bundle_entries=$(unzip -Z1 "$bundle")
reject 'A signed keyless bundle' grep -Eq '^META-INF/[^/]+\.(RSA|EC|DSA)$' <<< "$bundle_entries"

export TSUYU_STORE_PASSWORD=disposable-build-test
key="$temp/upload.p12"
keytool -genkeypair -alias upload -dname CN=Test -keyalg RSA -validity 365 \
  -keystore "$key" -storepass:env TSUYU_STORE_PASSWORD
keytool -exportcert -alias upload -keystore "$key" -storepass:env TSUYU_STORE_PASSWORD |
  sha256sum | cut -d' ' -f1 > "$temp/cert.sha256"

reject 'Unsigned APKs' "$check" --signed-apks "$temp/cert.sha256" "$standalone" "$store"
"$apksigner" sign --ks "$key" --ks-pass env:TSUYU_STORE_PASSWORD --out "$temp/standalone.apk" "$standalone"
"$apksigner" sign --ks "$key" --ks-pass env:TSUYU_STORE_PASSWORD --out "$temp/store.apk" "$store"
"$check" --signed-apks "$temp/cert.sha256" "$temp/standalone.apk" "$temp/store.apk"
printf '%064d\n' 0 > "$temp/other-cert.sha256"
reject 'APKs with the wrong certificate' "$check" --signed-apks "$temp/other-cert.sha256" "$temp/standalone.apk" "$temp/store.apk"

reject 'An unsigned bundle' "$check" --signed-bundle "$bundle" "$key" upload
jarsigner -keystore "$key" -storepass:env TSUYU_STORE_PASSWORD -signedjar "$temp/signed.aab" "$bundle" upload
"$check" --signed-bundle "$temp/signed.aab" "$key" upload
printf 'unsigned\n' > "$temp/unsigned-entry"
zip -jq "$temp/signed.aab" "$temp/unsigned-entry"
reject 'A partly unsigned bundle' "$check" --signed-bundle "$temp/signed.aab" "$key" upload
