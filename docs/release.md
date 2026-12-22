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
4. Merge the version bump to `main` like any change.

## Publish

1. Create a signed tag `vX.Y.Z` on the bump commit and push it. Only the owner tags.
2. The `release` workflow first runs `scripts/run-checks.sh full` on the tag, in a job without any key: all tests, the unsigned APKs, the store bundle and their artifact checks. Nothing is signed or published unless it passes. Then, in the `production` environment, it checks the tag against `version.properties`, builds and signs both APKs, verifies their signer and contents, then publishes the two versioned APKs and `SHA256SUMS`. It needs only the release key.
3. A failed run leaves at most a draft: fix the cause and run the workflow again for the same tag. Publication fails if the draft contains extra assets; review and remove any that do not belong before retrying. A published release is never overwritten; publish a newer version instead.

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
