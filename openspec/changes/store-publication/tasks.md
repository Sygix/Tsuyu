# Tasks

These tasks come from `multi-store-distribution`, with their wording unchanged apart from references. Its number is given at the end of each one.

## 1. Publication inputs

- [ ] 1.1 Record Play and F-Droid readiness inputs and current policy references, including the current F-Droid position on embedded dependency metadata; verify every unavailable input is listed as a blocked publication step rather than an assumed fact. (was 1.3)

## 2. Remaining checks of the delivered variants

- [ ] 2.1 Add TV-qualified Compose navigation tests for both variants, missing/restored update focus, Back and sub-screen restoration with testTags; verify with a resource comparison that this change adds no user-visible string in any of the five languages and no channel-change notice, and document the variant behavior. (was 2.5)
- [ ] 2.2 Run the store cleanup at every process start until it completes, started at application initialization, with a logged cause and no notice on failure; test a queued old worker before activity launch, an absent worker class, cancellation failure followed by a successful retry at the next start, and interrupted cleanup, proving that no store path can self-install. (was 3.2)
- [ ] 2.3 Run newer-version standalone -> store -> standalone upgrades with active clients and pending updater work; verify key, language, persistence and matching consent preservation, old server death/new binder delivery, and « Mises à jour automatiques : Désactivées » after the return. (was 3.4)
- [ ] 2.4 Test a store-style replacement of a running installation with automatic startup disabled, and one while a client holds a remote process and a UserService; verify `binderDied`, the end of the client's process and UserService, the stopped home with its start action focused and no success message, and a new binder only when persistence is ready. (was 3.6)
- [ ] 2.5 Keep all five languages available in store delivery and retain server/process entry points in base; verify bundletool-generated split installations can select every language and start the server, remote process and UserService. (was 4.2)
- [ ] 2.6 Verify release CI on GitHub: publish only checked APKs and their checksums with the release key and draft-only retries. Run the independent Play build automatically on a configured tag and manually for an existing tag, checking the AAB against the distinct upload identity before staging it with its checksum. Verify tag mismatch, missing required secrets and swapped identities fail the affected workflow, and unconfigured or failed Play signing does not block APK publication. (was 4.4)

## 3. Reproducible store APK

- [ ] 3.1 Rebuild the store APK in two clean pinned toolchains, including the F-Droid target environment, and verify reference-signature copying and signature validation; diagnose byte differences until reproduction succeeds and record exact tool versions. (was 5.2)
- [ ] 3.2 Prepare the fdroiddata recipe with store flavor, stable-tag update detection reading versionName and versionCode from the version file, automatic version updates, reference binary URL and allowed public developer certificate; verify metadata lint, that update detection reports a new stable tag's version from the file, and a local build, without submitting externally as part of implementation. (was 5.3)
- [ ] 3.3 Document the reproduction procedure and source/binary/license provenance, including known tooling constraints actually encountered; verify another clean run can follow it and a mismatch blocks release eligibility rather than changing signer. (was 5.4)

## 4. Submission and community materials

- [ ] 4.1 Verify manager-side package visibility for client names/icons, shared groups and caller labels; deliver the truthful QUERY_ALL_PACKAGES core-functionality justification and actual merged-permission/service inventory for submission. (was 6.1)
- [ ] 4.2 Write five-language listing metadata and changelogs, capture TV emulator screenshots and prepare store-sized assets; verify descriptions match each variant, recommend enabling automatic startup on store builds so the service resumes after a store update, and make no unsupported device claims. (was 6.2)
- [ ] 4.3 Write the privacy document and draft store declarations from audited app/dependency network behavior; verify unresolved hosting/contact/account inputs are listed as publication prerequisites rather than invented values. (was 6.3)
- [ ] 4.4 Add `docs/community-testing.md` and a structured compatibility issue template covering each device-validation stage with expected outcomes, sanitized evidence and fresh-install/upgrade distinctions; dry-run the protocol on the Android 14 TV emulator and fix ambiguous instructions. (was 6.4)
- [ ] 4.5 Add the README compatibility matrix with reviewed release-specific links, separate emulator evidence and clear partial/unverified statuses; verify no physical Android 9 configuration or other untested device is marked validated. (was 6.5)
- [ ] 4.6 Write concrete Play and F-Droid publication runbooks using the steps of the handoff in the archived change; verify signing/account gates, delivered-artifact tests, permission/privacy declarations and the « Availability » status vocabulary are covered. (was 6.6)
- [ ] 4.7 Add the README « Availability » table with one row for GitHub releases, Google Play and F-Droid, each with one status among prepared, testing, submitted, live and blocked and the next action or missing input where it applies, and the README recommendation to enable automatic startup on store builds; verify no row is live without a verified installation from that channel. (was 6.7)

## 5. Integrated acceptance

- [ ] 5.1 Run both variants' unit/navigation tests, server tests, lint and release artifact checks, including the repository-required `./gradlew test`; reuse exact-head CI evidence where applicable and record the artifact hashes/variants used for runtime tests. (was 7.1)
- [ ] 5.2 Regress baseline and Android 14 TV emulator startup, clients, boot, migrations and split installs with signed release builds; deliver evidence for store updater absence and unchanged standalone verified updating without claiming a store-delivered test from a sideloaded build. (was 7.2)
- [ ] 5.3 Verify headers/NOTICE, public diff hygiene, OpenSpec verification and `openspec validate --all --strict`; deliver an implementation-complete report separately from each store's external publication status. (was 7.3)

## Workflow follow-up

- Publication, account changes and external submissions need explicit authorization from the owner; approving this change does not grant it.
- After account setup and an authorized upload, run a real Play testing-track installation with a certificate and migration check, then any required closed-test period and production review.
- Submit the F-Droid contribution once a stable release provides its reference APK, then verify the installation it delivers.
- Missing external inputs stay blocked rows of the « Availability » table.
