# Tasks

All boxes are implementation work, not work done by the specification PR. One group is one PR. design.md "Order and parallel work" says which groups can run at once and which files each owns. In groups 1 to 5, a task that cannot avoid a behavior change other than the `User-Agent` of 4.4 stops and reports to Sygix. The files listed in design.md §0 are never edited.

**Group gate:** a group is done only when `./gradlew test lint assembleRelease bundleStoreRelease` and `scripts/check-artifacts.sh` pass on its last commit and `git ls-files '*.kt' '*.kts' '*.java' '*.aidl' | xargs grep -L 'SPDX-License-Identifier'` is empty. Only 3.3, 4.5 and 6.4 need the emulator; the other groups are checked on it by the final run in group 9.

## 1. App leftovers

- [x] 1.1 Remove `lifecycle-viewmodel-compose` from `app/build.gradle.kts` and `gradle/libs.versions.toml`. Done when `grep -rn 'viewmodel-compose' app gradle` is empty and both variants build.
- [x] 1.2 Remove `CatalogStorage.read()`; `DiscoveryViewModelTest` reads `catalogs.first()`. Done when the interface has no `read` and the Discovery tests pass with their assertions unchanged.
- [x] 1.3 Confirm on every `v*` tag that `PersistenceStore` never writes `started`, `attempts` or `outcome` as DataStore keys, then remove the three keys, their reads and removals, and the test `legacyDuplicatedRecordsMigrateWithoutLosingRecoveryOrBudgets`. Done when the PR lists the result per tag, `PersistenceStore.kt` has no `legacy` name and the other persistence tests pass unchanged. If a tag writes one of the keys, keep the migration and say so in the PR.
- [x] 1.4 Correct the `code-refactor` documents where they differ from the merged code: design.md §2, §7 and §8, tasks 2.2, 2.3 and 8.2, and tasks 6.1 and 6.2, now replaced by 8.2 and 8.3 of this change. Done when each cited passage describes the code as built, `openspec validate --all --strict` passes and the group gate passes.

## 2. One `attempt`

- [x] 2.1 Rename `BoundedIo.attempt` to `tryCall`, with no other change. Done when its two callers and `BoundedIoAttemptTest` use the new name and all tests pass.
- [x] 2.2 Add `attempt` per design.md §2. Done when pure tests show a value, an exception and a timeout returned as `Result`, an outer cancellation and an `Error` thrown, and a suspending block accepted.
- [x] 2.3 Use it at every site of the first table of design.md §2 and nowhere else. Done when the PR lists each site with its rule before and after, no function outside that table is in the diff apart from 2.1, the existing tests pass unchanged, and the group gate passes.

## 3. Generated JSON serializers

- [x] 3.1 Copy the v0.8.0 encoder and decoder of `UpdateStore` and `Releases` into the test sources and add the set of states and the captured GitHub answer of design.md §3. Done when, before any production change, both directions and the `parse(encode(parse(x)))` test pass, and the captured answer holds no personal data.
- [x] 3.2 Add the serialization compiler plugin at the Kotlin version and replace `org.json` in `UpdateStore` and `Releases`. Done when:
  - the tests of 3.1 pass unchanged;
  - tests show that each field listed in design.md §3 can be missing, one at a time, with today's result;
  - tests cover an unknown field, an unknown `result`, a body that is not JSON, and one value per row of the accepted differences;
  - `ReleasesTest` keeps its cases, with only the exception type changed;
  - `grep -rn 'org.json' app/src/standalone` is empty.
- [x] 3.3 On the emulator, install a standalone release build of the v0.8.0 tag signed with a test key, turn automatic updates on and finish an update check. Then install over it a release build of this branch signed with the same key **and keeping v0.8.0's version code**: with another one, Tsuyu resets this state on purpose and the check proves nothing. Done when the update options, last check and result are unchanged, the result is in the PR, and the group gate passes.

## 4. OkHttp for the update check and download

- [x] 4.1 Let `AndroidUpdateFiles` receive the function that opens a connection, and test today's `download` through it with scripted answers. Done when they cover success, four redirects accepted and a fifth refused, a redirect to HTTP refused, a missing, malformed and non-HTTP `Location`, a body over the announced size, withdrawal before the request and during the body, a timeout and a dropped connection with the file deleted, and an HTTP error.
- [x] 4.2 Add `GitHubHttp.kt` per design.md §4 and use it in `GitHubCatalog`. Done when `GitHubCatalogTest` passes unchanged, a test covers a body at the limit and one byte over, and a test asserts call, connect and read timeouts, both redirect flags and retry for the catalog, check and download clients.
- [x] 4.3 Move `GitHubReleases` to it and remove `readBounded`. Done when tests cover 200, a 3xx as a network failure, a body over 2 MiB, 429, 403 with and without remaining quota, each source of the retry time, a timeout and a network failure, with today's result for each.
- [x] 4.4 Move the download to it, with Tsuyu's `User-Agent` and the standard library's hex format in `verify`. Done when the tests of 4.1 pass with their scripted answers and assertions unchanged, a test checks the header, and `grep -rn 'HttpsURLConnection\|HttpURLConnection\|%02x' app/src/main app/src/standalone` is empty.
- [x] 4.5 On an API 28 and a recent emulator image, run a check and a download with a release build signed with a test key and a version lower than the published one; on one of them, throttle the network so that the download lasts more than 12 s. Done when, on both images, the published version is offered and its download completes and ends in the existing certificate error, which proves size and digest passed; the results and the throttled duration are in the PR; and the group gate passes, including the updater-free check of the store build.

## 5. Shared utilities

- [x] 5.1 Add `transact` and `emptyOnCorruption` and use them at the sites of design.md §5. Done when no store assigns an outer `var` inside `edit`, a test shows that `transact` returns the block's value and writes nothing when the block throws, one corruption handler remains, and the store tests pass with only the handler's name changed.
- [x] 5.2 Read boot count and update time through `RestartEvents` in `BootReceiver` and `AndroidUpdateHost`. Done when `grep -rn 'BOOT_COUNT\|lastUpdateTime' app/src/main app/src/standalone` finds `RestartEvents.kt` only, and a test shows that a missing boot count gives 0 to the update host and still fails for the restart events.
- [x] 5.3 In `:server` and `:ipc`, use `toHexString()` in `UpdateInstaller`, named arguments for `PersistenceWire` in `ServerControl`, and a separate object for `INSTALL_STATUS` and `DIAGNOSTICS_TOTAL`; move the `AccessAuthority.allowed` test helper out of `AccessAuthorityTest.kt` into a shared fixture file. Done when `grep -rn '%02x' app/src/main app/src/standalone server/src/main` is empty, `ManagerContractTest` pins the unchanged values, the server tests pass with their assertions unchanged, and the group gate passes.

## 6. Server connection recovery

- [x] 6.1 Do not cancel the package check of `ManagerLink.reconnect` on timeout. Done when a `ManagerLinkTest` that blocks this check past its deadline fails before the fix and passes after it, showing the check was not interrupted, and the existing retry and exit tests pass unchanged.
- [x] 6.2 Separate the phases of `ServerHandoff` and raise the wait for the answer to 20 s, per design.md §6. Done when tests show that an incomplete request, a peer closed before the answer and a failed close each leave the loop running and the next handover answered; that a failed publication and a failed `accept()` exit with 1; that a peer without the shell uid gets no answer; and that the two waits are 20 s for the answer and 5 s for the request.
- [x] 6.3 Close the received file in `ServerControl.installUpdate` and `installVerifiedUpdate` when the caller is refused. Done when a test for each method fails before the fix and shows the file closed after it, with the refusal unchanged.
- [x] 6.4 On the emulator, with the Shizuku-API demo app connected: a normal second launch; a second launch killed during the handover, followed by a normal one; Tsuyu's process killed; an app update while running. Done when the server and the demo survive the first three, the server exits and its user services end in the fourth, the results are in the PR, and the group gate passes.

## 7. GitHub secondary rate limit

- [x] 7.1 Use one rate-limit rule for updates and catalogs in `GitHubHttp.kt` and cap the stored retry time at 24 hours. Done when tests show that a 403 with `Retry-After` and quota remaining stores that retry time and blocks automatic checks until then, that a manual check still sends its request, that a 403 with neither sign stays a network failure, that a retry time beyond 24 hours from each header is stored as 24 hours, that a successful read clears it, that an automatic run sends nothing more while it applies or after a failed check, that `GitHubCatalogTest` passes unchanged, and the group gate passes.

## 8. Test audit

- [x] 8.1 Break the chosen production lines in grouped runs and measure coverage before the audit. Done when the PR lists each mutation with the tests that noticed it, every rule that none noticed has a test or a reason, and `git status` shows no trace of it.
- [x] 8.2 Move `ui/AccessViewModelTest` to `access/` and `ui/DiagnosticsViewModelTest` to `diagnostics/`. Done when `git diff -M` shows only package and import lines for this commit.
- [x] 8.3 List the rules asserted only by tests that the redesign deletes, and give each rule that outlives its screen a pure test. Done when the PR lists them, including Home's `busy` state (`NavigationTest`) and the QR content and external opening of a Discovery entry (`DiscoveryNavigationTest`).
- [x] 8.4 Add the missing tests found by the review: the download failure path of `UpdateController`, `HomeViewModel.focusStart`, and `PersistenceController` inspecting again after an inspection made in the `ERROR` phase. Done when each new test fails if its production line is broken.
- [x] 8.5 Merge duplicated fixtures: a ready server with defaults in `TestServerStub`, one pass-through `BoundedIo`, and one graph and language release helper instead of private copies and reflection. Done when each exists once and all assertions are unchanged.
- [x] 8.6 Sort the `:server` tests by the table of design.md §8. Done when every test class was judged, and the PR gives one line per removed or merged test with the case of the table and, where another test takes over, its name.
- [x] 8.7 Sort the `:app` tests the same way and remove `aStartRouteReadAcrossRecreationOpensPersistenceOnce`. Done when the PR gives the same list, no other test that the redesign deletes is in the diff, and the group gate passes.

## 9. Integration

- [x] 9.1 Run the OpenSpec verify workflow on this change and `openspec validate --all --strict`. Done when both pass and the results are in the last PR. Both pass.
- [x] 9.2 With release builds of the final commit of both variants on the emulator: update from v0.8.0 with saved state, start, stop, restart after a reboot, connect the Shizuku-API demo app, refresh a catalog, and check for updates. Done when each result matches v0.8.0 except for the scenarios of this change, recorded in the PR. Verified on the Android TV emulator with release builds, owner-approved substitute for the reference TV.
- [x] 9.3 Before the stable release, update the final build from inside Tsuyu to a higher version on the emulator, on Android 9 and a recent image, with a local copy of the GitHub API and a throwaway key, including a connection cut during the download. Done when the new version runs with its settings and authorizations kept, the cut is explained and a retry succeeds, recorded in the PR. Verified on the Android 9 TV emulator with release builds: settings, key and decisions are kept, and the update succeeds after a cut download. After the cut the version is offered again without its cause on screen, as in v0.8.0; `material3-tv-redesign` adds the reason. The recent image was not repeated: the owner asked for a single emulator run.

## Workflow follow-up

- Archive this change after `multi-store-distribution`, once merged and validated.
