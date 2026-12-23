#!/usr/bin/env bash
set -euo pipefail

release_text() {
  local notes
  notes="$(cd "$(dirname "$0")/.." && pwd)/docs/releases/${1#v}.md"
  if grep -q '[^[:space:]]' "$notes" 2>/dev/null; then
    printf '%s\n' --notes-file "$notes"
  elif [[ "$1" == *-* ]]; then
    echo --generate-notes
  else
    echo "::error::docs/releases/${1#v}.md is missing or empty; a stable release needs its text" >&2
    exit 1
  fi
}

if [ "$1" = --check-notes ]; then
  release_text "$2"
  exit
fi

tag=$1
notes=$(release_text "$tag")
mapfile -t options <<< "$notes"
cd "$2"
version=${tag#v}
apks=("tsuyu-$version-standalone.apk" "tsuyu-$version-store.apk")
files=("${apks[@]}" SHA256SUMS)
for file in "${files[@]}"; do
  [ -s "$file" ] || { echo "::error::$file is missing"; exit 1; }
done
checksums=$(sha256sum "${apks[@]}")
[ "$checksums" = "$(cat SHA256SUMS)" ] || { echo "::error::Release checksums do not match the APKs"; exit 1; }

state=$(gh release view "$tag" --json isDraft --jq .isDraft 2>/dev/null || echo missing)
case "$state" in
  missing)
    if [[ "$tag" == *-* ]]; then options+=(--prerelease); fi
    gh release create "$tag" --draft --verify-tag --title "$tag" "${options[@]}"
    ;;
  true) ;;
  *) echo "::error::Release $tag is already published"; exit 1 ;;
esac
gh release upload "$tag" "${files[@]}" --clobber

actual=$(gh release view "$tag" --json assets --jq '.assets[].name' | sort)
expected=$(printf '%s\n' "${files[@]}" | sort)
if [ "$actual" != "$expected" ]; then
  echo "::error::The draft does not contain exactly the checked release assets"
  diff -u <(printf '%s\n' "$expected") <(printf '%s\n' "$actual") || true
  exit 1
fi
gh release edit "$tag" --draft=false
