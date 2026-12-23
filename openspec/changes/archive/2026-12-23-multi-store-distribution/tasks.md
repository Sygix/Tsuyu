# Tasks

## 2. Implement build-time distribution capabilities

- [x] 2.1 Add matching store/standalone app and server flavors, keeping shared IPC/API compatible; verify each app resolves its matching server and generated Gradle task names are documented.
- [x] 2.2 Move updater code, activity declaration and updater-only dependencies/resources to standalone; inspect merged manifests and both payloads to verify store lacks release discovery, downloads, update workers/UI and installer implementation while retaining local ADB and persistence dependencies.
- [x] 2.3 Add the narrow graph/home distribution boundary and preserve remaining navigation; verify store has no updater notice/action, store keeps the persistence screen with « Désactiver le démarrage automatique » and « Renouveler l'autorisation », and standalone behavior remains covered by existing update tests.
- [x] 2.4 Replace the concrete server installer dependency with flavor-specific behavior while retaining manager IPC transaction positions; verify unauthorized calls fail, store calls return unsupported and close descriptors, and standalone installation checks still pass.

## 3. Make migrations preserve data and disable stale work

- [x] 3.1 Implement idempotent transition cleanup for the two unique work names, managed update cache, saved updater intent, keeping the recorded versionCode, using a single DataStore owner; test success, repeated execution, corrupted state, bounded failures and prevention of arbitrary-path deletion.
- [x] 3.3 Implement the standalone replacement rule: persist the versionCode observed at process start and the versionCode of each installation the updater starts, and gate every automatic check, download and installation on a bounded startup comparison that turns automatic updating off and drops the offer and files when the installed versionCode matches neither. Add JUnit tests that fail without the rule for: store-to-standalone return, manual installation of a later standalone APK, update installed by the updater (setting kept), unchanged version after restart, missing record (recorded as the first observation, setting kept), a worker that becomes runnable before any activity, and an unreadable or timed-out record (no automatic work in that process).
- [x] 3.5 Document in the README the supported migration prerequisites, that Google Play may replace an installation made from the GitHub APK with its store build at a later version, how to return to the GitHub build with a later version, and that automatic updating is off after any replacement the updater did not perform; verify the guidance never promises same-version/downgrade replacement and that the app shows no notice for these cases.

## 4. Produce and verify distribution artifacts

- [x] 4.1 Add the committed version file and make the build read versionName and versionCode from it only, failing when the versionCode differs from the existing formula applied to the versionName or a value is missing, and remove the version environment variable; produce the standalone APK, store APK and store AAB with that version and the existing package identity. Test the formula check, verify a build of a tagged revision without any variable carries the recorded version, and verify `tsuyu.apk` retains its standalone meaning using the existing release parser tests and artifact inspection.
- [x] 4.3 Inspect packaged native dependencies, ABI coverage and page alignment against current TV store requirements; deliver either verified compliance evidence or a verified no-native-libraries result.
- [x] 4.5 Add artifact-level checks to CI for store updater exclusion, variant/version parity with the version file and expected manifest entries; verify a deliberately wrong artifact/capability fails the corresponding check rather than testing only its implementation shape.
- [x] 4.6 Update the release runbook and the CI/release section of AGENTS.md with the version-bump commit that precedes each tag, the actual generated Gradle tasks, artifact names and signature-check steps; verify instructions cover `./gradlew test`, both release APK builds and the store bundle task without machine-specific configuration.
- [x] 4.7 Keep the published 0.5.0 alias as the transition for legacy updaters. Simulate a later release to verify that it stages and publishes only the two versioned APKs and their checksums, and that publication rejects a draft that still contains the alias.

## 5. Establish reproducible store APK builds

- [x] 5.1 Make release variants built without signing inputs unsigned by removing the debug-signing fallback, and exclude AGP dependency metadata from both outputs with `dependenciesInfo { includeInApk = false; includeInBundle = false }`; verify that signature verification reports the keyless APKs and AAB as unsigned, that no dependency-metadata block is present in them, that the independent recipe needs neither production keys nor a version variable, and that the developer documentation explains how to sign a keyless build for a device test.

## Moved and dropped tasks

- Moved to `store-publication`, with the requirements they serve: 1.3, 2.5, 3.2, 3.4, 3.6, 4.2, 4.4, 5.2 to 5.4, 6.1 to 6.7 and 7.1 to 7.3.
- Dropped: 1.1 and 1.2. They prepared the code of groups 2 and 3, which is delivered and checked; no separate baseline or inventory was recorded.

## Workflow follow-up

- Archive this change after `consent-and-persistence-controls` and `android9-compatibility`, then run strict validation on the merged specs. `store-publication` holds the submissions and what remains to be checked.
