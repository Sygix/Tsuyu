# Implementation and publication handoff

## Entry point

Change: `multi-store-distribution`.
Planning branch: `docs/spec-android9-stores`.
Prerequisite: implemented and archived `android9-compatibility`. Archive order: `consent-and-persistence-controls`, then `android9-compatibility`, then this change.

This planning PR does not deliver code, APKs, account setup or store approval. After scope approval and the prerequisite, read proposal, design, three deltas and tasks, then use `/opsx-apply multi-store-distribution` in a dedicated implementation session.

## Build and migration deliverables

1. Store/standalone source sets and matching server capabilities.
2. Store payload with no internal updater implementation and a safe authenticated unsupported manager transaction.
3. Silent store cleanup of old jobs/files/opt-in, retried at every process start and logged on failure, tested across newer-version variant migrations, including background-first and never-manually-opened store installations.
4. The standalone replacement rule: automatic updating returns to off when the installed versionCode is neither the one last observed nor one the updater started installing.
5. A committed version file read by the build, with a release job that refuses a tag that does not match it.
6. Coherent release artifacts: `tsuyu-X.Y.Z-standalone.apk` and `tsuyu-X.Y.Z-store.apk` signed with the release key, and an independent `Play bundle` workflow artifact with `tsuyu-X.Y.Z-store.aab` signed with the Play upload key; keyless release builds are unsigned. The 0.5.0 release retains its standalone alias as a bridge.
7. A reproducible, developer-signed store APK and prepared F-Droid recipe that reads the version file.
8. Five-language metadata, TV emulator screenshots, privacy/declaration drafts, release runbooks, community protocol, evidence-linked README matrix and README « Availability » table.

The store build keeps the whole persistence screen, including « Désactiver le démarrage automatique » and « Renouveler l'autorisation », and has no updater action. This change adds no user-visible string and no channel-change notice.

Confirm generated Gradle task names after flavor creation. Expected app tasks include:

```sh
./gradlew test
./gradlew :app:testStoreReleaseUnitTest :app:testStandaloneReleaseUnitTest
./gradlew :app:lintStoreRelease :app:lintStandaloneRelease
./gradlew :app:assembleStoreRelease :app:assembleStandaloneRelease :app:bundleStoreRelease
```

The module library tasks depend on the final variant wiring; the required suite must include both server behaviors. Verify compiled artifacts, not only unit tests or debug manifests.

## Publication worksheet

Track each channel independently in the README « Availability » table as **prepared**, **testing**, **submitted**, **live** or **blocked** with its reason. A built artifact is not a live listing. The following console/release actions require the owner's authorization and supplied account inputs.

### Google Play

1. Confirm account identity/eligibility and whether an app entry or signing enrollment already exists.
2. Create/select the application and Android TV form factor. Confirm the current target/API, AAB, ABI/page-size and TV asset requirements.
3. Before open/production rollout, configure Play App Signing with the existing developer release signing identity using Play's encrypted import flow. Register the separate upload key that signs the AAB. Compare public certificates; do not expose signing secrets in issues or logs. Google then holds a copy of the key the standalone updater trusts: this is a recorded, accepted consequence of using one key on every channel.
4. Fill the five-language listing, screenshots, support contact, public privacy URL, audience/content rating, advertising/data declarations and app-access/reviewer instructions.
5. Complete any required package-visibility declaration from the audited core-interoperability use case. Document any dependency-added service permissions accurately. If the permission is refused, mark the channel blocked; the fallback in design section 7 needs its own change.
6. Download the signed AAB from the `Play bundle` workflow (use manual dispatch for an already published tag if needed). Upload it to an internal testing track; install through that track and record the delivered certificate and split layout.
7. Execute startup, client, language, boot and newer-version migration tests against that installation, including a store update with automatic startup disabled and one while a client is busy, and the replacement of an installation made from the GitHub APK. Internal App Sharing alone does not establish production signing compatibility.
8. If applicable to the account, run the currently required closed test (the checked policy specifies at least 12 testers opted in continuously for 14 days for covered newer personal accounts), then apply for production access.
9. Resolve store review feedback and obtain authorization for the production rollout; record the actual live URL only after availability is verified.

### F-Droid

1. Ensure public sources, licenses, complete metadata and a stable tagged reference `tsuyu-X.Y.Z-store.apk` are available after an authorized release.
2. Reproduce that exact APK from its clean source revision with the documented toolchain; verify that signature copying validates against the pinned developer certificate.
3. Prepare the fdroiddata metadata for `fr.sygix.tsuyu` with the store flavor, stable-tag update detection that reads versionName and versionCode from the committed version file, automatic version updates, reference binary URL and AllowedAPKSigningKeys.
4. Run the current fdroidserver metadata lint/update-detection/build workflow; record the tool version and results. A byte or signature mismatch blocks this version, not a fallback signer.
5. With authorization, submit the metadata contribution and respond to maintainer build/policy feedback.
6. Once published, install the repository-delivered APK, verify its certificate and variant, and test a newer-version upgrade over compatible existing data.

## Community protocol to ship

Create `docs/community-testing.md` and a structured compatibility issue template during implementation. Each step needs a visible expected result and a place for pass/fail/not-tested plus sanitized evidence:

1. Identify public build/version, variant/channel, artifact hash or URL, brand, Android version and date. Separate emulator from physical device.
2. State fresh install or upgrade. Preserve an existing installation unless the tester explicitly chooses otherwise.
3. Check D-pad focus, Back, screen readability, all language choices and the presence/absence of update UI for the variant.
4. Enable debugging through the existing guided flow; check authorization refusal, then explicit acceptance with 'Always allow'. Record missing settings/endpoint accurately.
5. Verify live shell service and survival after the launch connection closes; reopening the manager must reflect actual liveness.
6. Use a baseline-compatible Shizuku-API demo: binder callback/ping, deny/allow, process shell output, UserService, revoke and effective cleanup. Add SygixOs where its own minimum permits.
7. Enable persistence after its disclosure. Reboot with the manager process absent; verify new binder and retained matching consent. Explain why force-stop is a distinct negative case.
8. Disable/re-enable debugging; verify truthful recovery and stored-key reuse where supported.
9. Install a newer provided signed version and check retained language/key/persistence/consent plus old-server death/new-server attachment.
10. Run standalone verified-update/opt-in checks or store no-updater checks. Record old pending work cancellation for cross-variant migration. Deep network/payload evidence can be maintainer-supplied; a screenshot alone cannot prove absence of background code.
11. For failure, give exact stage, expected/observed state, bounded-timeout outcome, reproduction count and a relevant sanitized log excerpt or screenshot. Do not request full device dumps.

Review checklist: artifact identified, required stages evidenced, result reproducible or limitation precisely bounded, private details removed, appropriate confidence label. The README links the reviewed report and release. Community validation means reviewed submitted evidence, not an unperformed maintainer reproduction. A later regression gets a version-specific entry without erasing the historical success.

## Completion and archive

Complete local tasks with strict OpenSpec validation, required tests, compiled-artifact checks and the real Android 14 regression. Keep actual Play delivery and F-Droid inclusion as separate rows of the « Availability » table until performed.

No task authorizes a merge, tag, account change or external submission by itself. After implementation merge and required real-TV validation, archive this change and validate the resulting specs; the publication-readiness requirements remain binding for later submissions.
