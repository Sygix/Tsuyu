# Release runbook

## Artifacts

| Asset | Gradle task | Signed with | Used by |
| --- | --- | --- | --- |
| `tsuyu-X.Y.Z-standalone.apk` | `assembleStandaloneRelease` | release key | GitHub downloads and the in-app updater |
| `tsuyu-X.Y.Z-store.apk` | `assembleStoreRelease` | release key | F-Droid reference binary |
| `tsuyu-X.Y.Z-store.aab` | `bundleStoreRelease` | Play upload key | Google Play submission |
| `SHA256SUMS` | each workflow | | checksums of the files it publishes |

All come from the same tagged revision and carry the same package, versionName and versionCode. The APKs are universal: one file for every ABI. Gradle writes them as `tsuyu-X.Y.Z-<variant>-release[-unsigned].apk` and `tsuyu-X.Y.Z-store-release.aab`. The 0.5.0 release retains `tsuyu.apk` as a bridge for updaters from 0.4.0 and earlier. Later releases publish only the versioned APKs; the updater still accepts `tsuyu.apk` on older releases.

## Prepare

1. Choose the version `X.Y.Z` or `X.Y.Z-(alpha|beta|rc).N`.
2. Update `version.properties`: `versionName` and the matching `versionCode` (the build prints the expected code when they differ).
3. Run `./gradlew test lint assembleRelease bundleStoreRelease`, then `scripts/check-artifacts.sh app/build/outputs/apk/standalone/release/tsuyu-X.Y.Z-standalone-release-unsigned.apk app/build/outputs/apk/store/release/tsuyu-X.Y.Z-store-release-unsigned.apk app/build/outputs/bundle/storeRelease/tsuyu-X.Y.Z-store-release.aab`.
4. For a stable version, write the release text in `docs/releases/X.Y.Z.md`; the workflow fails at its first step when it is missing or empty. A pre-release without this file gets GitHub's generated list.
5. Merge the version bump and the release text to `main` like any change.

## Publish

1. Create a signed tag `vX.Y.Z` on the bump commit and push it. Only the owner tags.
2. The `release` workflow first runs `scripts/run-checks.sh full` on the tag, in a job without any key: all tests, the unsigned APKs, the store bundle and their artifact checks. Nothing is signed or published unless it passes. Then, in the `production` environment, it checks the tag against `version.properties`, builds and signs both APKs, verifies their signer and contents. Last, in the `publication` environment, it publishes the two versioned APKs and `SHA256SUMS` with the release text. It needs only the release key.
3. A failed run leaves at most a draft: fix the cause and run the workflow again for the same tag. Publication fails if the draft contains extra assets; review and remove any that do not belong before retrying. A published release is never overwritten; publish a newer version instead.

## Schedule the publication

The wait timer of the `publication` environment holds the `publish` job once the files are signed and checked, without a runner. At 0 the release is published at once. Like `production`, the environment accepts only `v*` tags; every timer update must send `deployment_branch_policy` again, as `set_timer` does, or the restriction is removed.

GitHub reads the timer when the job starts to wait, about 15 minutes after the tag. A later change does not move a publication that is already waiting, and setting the timer to 0 makes the waiting job fail. The artifacts expire after seven days, so do not wait longer than six.

```bash
export GH_REPO=Sygix/Tsuyu
tag=vX.Y.Z
at='2030-01-31 00:00'

set_timer() {
  gh api -X PUT "repos/$GH_REPO/environments/publication" --input - --jq '.protection_rules' <<JSON
{"wait_timer":$1,"deployment_branch_policy":{"protected_branches":false,"custom_branch_policies":true}}
JSON
}
minutes_left() {
  local minutes=$(( ($(TZ=Europe/Paris date -d "$at" +%s) - $(date +%s) + 59) / 60 ))
  [ "$minutes" -gt 0 ] && echo "$minutes"
}
```

1. Set the timer, then push the signed tag; without a timer the tag must not leave, since the release would come out at once. Left alone, the release comes out about 15 minutes after the chosen time, never before it.

   ```bash
   minutes=$(minutes_left) && set_timer "$minutes" && git push origin "$tag"
   until run=$(gh run list -w release.yml -b "$tag" -L 1 --json databaseId --jq '.[0].databaseId // empty') && [ -n "$run" ]; do sleep 5; done
   ```

2. When `verify` and `build` have passed and `publish` is waiting, restart only the wait to land on the chosen minute. The signed files are kept.

   ```bash
   gh run cancel "$run" && gh run watch "$run"
   minutes=$(minutes_left) && set_timer "$minutes" && gh run rerun "$run" --failed
   ```

3. Check that the job is waiting and when it will start.

   ```bash
   gh api "repos/$GH_REPO/actions/runs/$run/pending_deployments" --jq '.[] | (.wait_timer_started_at | sub("\\.[0-9]+Z$"; "Z") | fromdate) + .wait_timer * 60 | todate'
   ```

4. Once the release is out, and not before, put the timer back to 0 for the next one: `set_timer 0`.

To cancel, run `gh run cancel "$run"` before the chosen time: no release or draft is created. To publish later, set the timer again (0 for at once) and run `gh run rerun "$run" --failed`.

## Build the Google Play bundle

The separate `Play bundle` workflow runs on a release tag once the repository variable `TSUYU_UPLOAD_CERT_SHA256` is set. To build or rebuild for an existing tag from `v0.5.0` onward, open **Actions → Play bundle → Run workflow**, leave the branch set to `main` and enter the tag. Earlier tags lack the build or artifact checks required by this workflow. The workflow verifies the bundle's package and version and requires the upload signature to cover its contents. Download `play-bundle-vX.Y.Z` from the run's **Artifacts** before it expires after seven days; it contains the AAB and `SHA256SUMS`. Uploading to Play Console is a separate step: wait until the `release` run of the same tag has passed, since this workflow does not run the tests. A skipped or failed Play build does not affect the GitHub release.

## Signing secrets

Configure the signing inputs independently in the `production` environment:

- release key: `TSUYU_KEYSTORE_BASE64`, `TSUYU_STORE_PASSWORD`, `TSUYU_KEY_ALIAS`, `TSUYU_KEY_PASSWORD`;
- Play upload key: `TSUYU_UPLOAD_KEYSTORE_BASE64`, `TSUYU_UPLOAD_STORE_PASSWORD`, `TSUYU_UPLOAD_KEY_ALIAS`, `TSUYU_UPLOAD_KEY_PASSWORD`.

Expected certificates are kept outside the secrets, so swapped or wrong keystores are detected:

- `.github/signing/release-certificate.sha256`: SHA-256 of the release certificate, already used by published releases;
- the repository Actions variable `TSUYU_UPLOAD_CERT_SHA256`: SHA-256 of the Play upload certificate. Set it at repository level so it is available when GitHub decides whether to start the Play job.

Each workflow fails before building if its signing inputs are missing or its keystore does not hold the expected certificate. Play also rejects a certificate equal to the APK release certificate.

## Verify locally

Use the Android SDK platform and Build Tools declared in the Gradle files and the workflows. Gradle and the artifact checks use Build Tools `37.0.0`.

- After building the unsigned APKs and bundle, `bash scripts/test-artifacts.sh` runs the same artifact checks as CI with a disposable signing key.
- `apksigner verify --print-certs <apk>` prints the release certificate digest for both APKs.
- `keytool -printcert -jarfile tsuyu-X.Y.Z-store.aab` prints the upload certificate.
- `sha256sum -c SHA256SUMS` in the download folder.
