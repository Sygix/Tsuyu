# Tasks

All boxes are implementation work, not work done by the specification PR. No task changes user-visible behavior, strings (other than removing the three unused ones), stored data, AIDL or wire formats; a task that finds it cannot avoid a behavior change stops and reports to Sygix instead of changing a spec. The files listed in design.md §0 are never edited.

**Group gate:** a group is done only when `./gradlew test lint assembleRelease bundleStoreRelease` and `scripts/check-artifacts.sh` pass on its last commit, the app installs and starts on the Android TV emulator, and `git ls-files '*.kt' '*.kts' '*.java' '*.aidl' | xargs grep -L 'SPDX-License-Identifier'` is empty. Groups 4, 5, 7 and 10 also need the emulator or TV checks named in their last task.

## 1. P1 – Graph and unused strings

- [x] 1.1 Remove `access_revoke_effect`, `access_revoke_named` and `diagnostics_allowed` from `values`, `values-fr`, `values-de`, `values-es` and `values-it`. Done when `grep -rn 'access_revoke_effect\|access_revoke_named\|diagnostics_allowed' app/src` is empty and lint reports no new issue.
- [x] 1.2 Replace the fully qualified names in `TsuyuGraph.kt` with imports, without changing construction order. Done when the file has no `fr.sygix.tsuyu.`, `kotlinx.coroutines.` or `android.` qualified name outside its imports and all tests pass unchanged.
- [x] 1.3 Give `BoundedIo` explicit `threads` and `queue` constructor parameters with today's 2 and 2 as defaults for tests, and build the shared `io` (4 threads, 4 queued), `updateIo`, `workerIo`, `updateCommitIo` and the per-ViewModel `screenIo()` in `TsuyuGraph` per design.md §1. Done when a `BoundedIoTest` shows a start and a short call completing on the shared instance without `Failure.BUSY` while three calls stay blocked for the whole test, tests show an update check and both background runners completing while the shared instance is full, a test shows calls stuck in earlier Access and Diagnostics visits blocking neither a start nor the next visit, and the existing `BUSY` test still passes on a 2/2 instance.
- [x] 1.4 Remove every `= BoundedIo()` default in production code and pass the graph's instances, assigned per design.md §1, to `StartCoordinator`, `PersistenceController`, `RestartRunner`, `KeyRefreshRunner`, `AccessViewModel`, `DiagnosticsViewModel`, `UpdateController` and the standalone distribution; keep `LanguageWriteBarrier`'s own instance. Done when `grep -rn 'BoundedIo()' app/src/main app/src/standalone app/src/store` lists only `TsuyuGraph.kt` and `LanguageWriteBarrier.kt`.
- [x] 1.5 Build `RestartRunner`, `KeyRefreshRunner` (with its adb client), `CatalogStore` and `GitHubCatalog` in `TsuyuGraph` and read them from `RestartWorker`, `KeyRefreshWorker` and `DiscoveryActivity`. Done when `grep -rn 'RestartRunner(\|KeyRefreshRunner(\|CatalogStore(\|GitHubCatalog(' app/src/main app/src/standalone` finds constructions in `TsuyuGraph.kt` only, `RestartRunnerTest`, `KeyRefreshRunnerTest` and the Discovery tests pass unchanged, and the group gate passes.

## 2. P2 – Shared helpers

- [x] 2.1 Add `BoundedIo.attempt(timeout, cancel, block): Result<T>` per design.md §2. Done when tests show success, an exception and a timeout returned as `Result`, and an outer cancellation rethrown, not wrapped.
- [x] 2.2 Use `attempt` at the ViewModel boundaries that repeat the `io.call` try/catch (`AccessViewModel`, `DiagnosticsViewModel`, `LanguageViewModel` and `UpdateViewModel`), keeping each site's failure mapping. Done when no ViewModel catches `TimeoutCancellationException` around `io.call` and `AccessViewModelTest`, `DiagnosticsViewModelTest`, `UpdateViewModelTest` and the language tests pass unchanged.
- [x] 2.3 Add `tsuyuViewModel { graph -> }` and replace the factories in `MainActivity`, `AccessActivity`, `DiagnosticsActivity`, `PersistenceActivity`, `DiscoveryActivity`, `LocalizedActivity` and `UpdateActivity`, keeping `distribution.homeCreated()` inside Home's creation lambda. Done when `grep -rn 'ViewModelProvider.Factory\|viewModelFactory' app/src/main app/src/standalone` finds only the helper, and a test shows `homeCreated()` runs once per Home ViewModel creation and not on recreation.
- [ ] 2.4 Add `RestartEvents.now(context, event)` and use it in `TsuyuGraph` and `RestartWorker`. Done when neither file reads `BOOT_COUNT` or `lastUpdateTime` directly, a Robolectric test shows `now` matches `current` for the device's boot count and update time, `RestartEventsTest` passes unchanged, and the group gate passes.

## 3. P3 – One focus policy

- [x] 3.1 Before any change, add characterization tests that pin the outputs of `FocusPolicy.restore`, `AccessViewModel.fallback`, `DiagnosticsViewModel.restore` and the fallback in `DiscoveryViewModel.changeSources`: kept item, next item, previous item, first and last removed, everything removed, unknown id, empty lists and Diagnostics' `REFRESH`/`BACK`. Done when they pass on the current code.
- [x] 3.2 Add `FocusPolicy.neighbour(wanted, before, after, fallback)` per design.md §3 with its own pure test class (kept, next, previous, fallback, no wrap-around). Done when the tests pass.
- [ ] 3.3 Replace the four algorithms with `neighbour`, keeping each site's edge handling at the call site. Done when the characterization tests from 3.1 pass unchanged, the old functions are gone, `NavigationTest`, `AccessNavigationTest`, `DiagnosticsNavigationTest` and `DiscoveryNavigationTest` pass, and the group gate passes.

## 4. P4 – Routing events and ViewModel cleanups

- [x] 4.1 Add `HomeEvent` and move the decisions of `MainActivity.handleAction` into `HomeViewModel` per design.md §4: the start route, return-focus recording before each sub-screen, `RETURN` and the persistence entry flag. Done when `MainActivity` only maps events to Android calls, `HomeViewModelTest` covers each action's event and that the return focus is recorded before the event, and a Robolectric test shows an event emitted while the activity is stopped is delivered once after it restarts and not again after recreation.
- [x] 4.2 Do the same for `PersistenceActivity` (`RESUME_HOME`, `SETTINGS`) and `DiagnosticsActivity` (`START`, `ACCESS`). Done when neither activity branches on an action, ViewModel tests cover each event, and `PersistenceNavigationTest` and `DiagnosticsNavigationTest` pass unchanged.
- [x] 4.3 Make every `HomeViewModel` constructor parameter required and `manual` non-null, delete the null-`manual` start path, and add a test fixture builder for Home. Done when `HomeViewModel.kt` has no `= MutableStateFlow(` default, no `manual?.` and no `coordinator.start()` fallback, and `HomeViewModelTest` and `NavigationTest` pass through the fixture.
- [x] 4.4 Make `AccessUi.presentation` lazy and store `CatalogSource.entries` once. Done when a test shows two `AccessUi` with equal fields are equal before and after reading `presentation`, a test shows `entries` returns the same list instance on repeated reads, and `AccessViewModelTest` and `DiscoveryViewModelTest` pass unchanged.
- [ ] 4.5 On the Android TV emulator with `assembleStandaloneRelease`, open each Home entry (start, persistence from start route and from the tile, language, updates, apps, diagnostics, discovery, settings, return to caller), press Back from each and check focus returns to the entry; from persistence use « resume » to Home, from diagnostics use start recovery and open access. Done when every route behaves as on v0.8.0, recorded in the PR, and the group gate passes.

## 5. P5 – Discovery logic out of composables

- [x] 5.1 Add `DiscoveryActions` and change `DiscoveryScreen` to take it instead of `DiscoveryViewModel`. Done when `DiscoveryScreen.kt` does not import or reference `DiscoveryViewModel` and `DiscoveryNavigationTest` passes unchanged.
- [x] 5.2 Move the confirm button's choice between `load()` and `confirm()` into `DiscoveryViewModel.confirm()` and keep `identitySeen` in the composable, per design.md §5. Done when `DiscoveryScreen.kt` has no `storageUnavailable` branch that calls an action, `DiscoveryViewModelTest` covers storage-unavailable retry then confirm, and UI tests show the page does not open before the identity has been fully visible, nor after the open entry's destination changes until the new identity has been.
- [ ] 5.3 On the Android TV emulator, browse the list, open details, scroll to the publisher identity, open the page and the QR code, trigger a storage error and retry, and press Back at each level. Done when behavior and focus match v0.8.0, recorded in the PR, and the group gate passes.

## 6. P6 – Tests that survive the screen rewrite

- [ ] 6.1 Move `ui/AccessNavigationTest` and `ui/AccessViewModelTest` to `access/`, `ui/DiagnosticsNavigationTest` and `ui/DiagnosticsViewModelTest` to `diagnostics/`, and `ui/PersistenceNavigationTest` to `persistence/`, changing only package and imports. Done when `git diff -M --stat` shows renames with package-line changes only and the test count is unchanged.
- [ ] 6.2 For every focus or state policy asserted by a Compose layout test (initial focus per state, safe defaults, fallback after removal, Back targets), add a pure assertion on the presenter or ViewModel state. Done when the PR lists each Compose assertion with its pure counterpart, every listed policy has one, the Compose tests are unchanged, and the group gate passes.

## 7. P7 – One refresh per resume, QR off the main thread

- [ ] 7.1 Add a Robolectric test that counts coordinator and persistence refreshes for a `MainActivity` cold start, a later server change, a later persistence change and a later resume. Done when it records today's counts (three at cold start) on the current code.
- [ ] 7.2 Change the server, persistence and settings collectors to skip their current value per design.md §7. Done when the test from 7.1 shows one refresh of each at cold start and exactly one more for each later event, and `HomeViewModelTest` and `NavigationTest` pass unchanged.
- [ ] 7.3 Add `rememberQrBitmap(content, size)` to `ui/QrCode.kt` and use it in `UpdateActivity`. Done when no `QrCode.bitmap` call remains in a composable body, and a test shows the update QR appears after encoding while focus stays on the main action and the QR area is never focusable.
- [ ] 7.4 On the Android TV emulator: cold start, return from Android settings with debugging toggled, return from each sub-screen, reboot then open the app, and open the update screen with release notes. Done when the shown state is current each time, the QR code appears, recorded in the PR, and the group gate passes.

## 8. S1 – Manager contract

- [x] 8.1 Add `ManagerContract` to `:ipc` per design.md §8 with a test for `userIdOf` at 0, 99 999, 100 000 and 1 010 000. Done when the test passes.
- [ ] 8.2 Use it in the Tsuyu-authored files listed in design.md §8. Done when `grep -rn '"fr.sygix.tsuyu.manager"\|== 2000\|!= 2000\|/ 100000\|100_000' app/src server/src/main ipc/src` finds only `ManagerContract`, the manifest and the excluded files, a test asserts the manifest provider authority equals `ManagerContract.AUTHORITY`, `ManagerProviderTest` and the server tests pass unchanged, and the group gate passes.

## 9. S2 – ServerControl

- [x] 9.1 Add a `serverControl(...)` test fixture and move `ServerControlTest` and the other server tests that build `ServerControl` to it. Done when they pass unchanged in assertions.
- [ ] 9.2 Add `asManager { }` and `asManagerCleared { }` and make every collaborator a non-null parameter without default. Done when `ServerControl.kt` has one `enforceManager` call site, no `requireNotNull(` and no `= null` parameter, a test calls every AIDL method with a non-manager uid and gets `SecurityException`, the legacy methods still exist with their current results, and the group gate passes.

## 10. S3 – ServerMain split

- [x] 10.1 Extract `ServerArgs.parse` with precompiled patterns. Done when a pure test covers valid args and each rejection (count, token, generation, user id range) and `ServerMainTest` passes unchanged.
- [x] 10.2 Extract `ServerHandoff` (socket name, claim or handoff, accept loop) taking the `Deadline` from `run`, and change `LocalSocketConnection.connect` to take that `Deadline`. Done when `LocalSocketConnection.kt` constructs no `Deadline`, `LocalSocketConnectionTest` passes, and a test covers an invalid token and an invalid next generation answered with `false`.
- [x] 10.3 Extract `ManagerLink` (publish, death link, reconnect schedule, three attempts then exit) with injected scheduler and exit. Done when tests cover publish, reconnect after death, two failed reconnects then success, and three failures then exit.
- [x] 10.4 Replace the ad-hoc `ThreadPoolExecutor` with `deadline.call(Deadline.Use.LIFECYCLE)`, without cancelling the package check that follows a publication, close the `Deadline` after a handoff, build the collaborators in `ServerGraph`, and reduce `run` to the orchestration order of design.md §9. Done when `ServerMain.kt` has no `ThreadPoolExecutor` or `submit`, `run` is under 60 lines, and all server tests pass.
- [ ] 10.5 On the Android TV emulator or the TCL Google TV running Android 14, with the Shizuku-API demo app connected: first start; a second start while running (handoff, `TSUYU_READY_` with the new generation, demo still connected); an app update while running; killing the manager process (server reconnects, demo keeps or regains its binder). Done when all four match v0.8.0, recorded in the PR without device details, and the group gate passes.

## 11. S4 – Small server cleanups

- [x] 11.1 Before any change, read the AOSP source of `RemoteCallbackList.register` for API 28 through the compile SDK and record in the PR whether registering an already registered binder is idempotent and returns `true` on every level. Done when the PR cites the checked source for each level and states the decision.
- [x] 11.2 If 11.1 confirms idempotence on every level, remove `DiagnosticsChanges.isRegistered`; otherwise keep it. Done when a test registering the same observer twice then broadcasting once delivers one callback, in both cases.
- [x] 11.3 Pin `ClientIdentity.packageObservation` behavior with tests (single registration, concurrent caller returns without waiting or failure, failure reported then retried, interrupt propagated), then simplify it per design.md §10. Done when the tests pass before and after.
- [x] 11.4 Use the Kotlin standard library's `toHexString()` in `ServerMain.socketName` and `ClientIdentity`, precompile the regexes in `ServerArgs`, `ProcessSupervisor` and `PersistenceControl`, and remove `AccessAuthority.rationale()` with its test assertion. Done when `grep -n 'Regex(' ` in those files shows only constants, `grep -rn '%02x' server/src/main` finds nothing, and a test pins `socketName` for a fixed token.
- [ ] 11.5 Remove code production never reaches: the `pm install-abandon` fallback in `UpdateInstaller`, whose `abandonSession` becomes a required parameter; `AccessAuthority.allowed(uid)`; and the cleanup after `Looper.loop()` in `ServerMain.run`. Done when `grep -rn 'install-abandon' server/src` finds nothing, `UpdateInstallerTest` checks every abandoned and every kept session through `abandonSession`, the access tests keep their assertions through `decision(uid)`, and the group gate passes.

## 12. S5 – Persistence wire type

- [x] 12.1 Add `PersistenceWire` to `:ipc` per design.md §11. Done when a golden test compares `toBundle()` with a bundle built with today's keys (with and without `expiry`), and `fromBundle` decodes an unknown preparation as `UNKNOWN` and a missing `expiry` as `null`.
- [ ] 12.2 Write it in `ServerControl` and read it in `PersistenceController` and `AndroidUpdateHost`. Done when `grep -rn '"schedulable"\|"expiry"' app/src/main app/src/standalone server/src/main` finds only `PersistenceWire`, `PersistenceControllerTest`, `PersistenceControlTest` and the update tests pass unchanged, and the group gate passes.

## 13. Integration

- [ ] 13.1 Run the OpenSpec verify workflow on this change and `openspec validate --all --strict`. Done when both pass and the PR lists the result.
- [ ] 13.2 Build `./gradlew assembleRelease` for both variants and repeat 4.5, 5.3, 7.4 and 10.5 on the final commit on the TCL Google TV running Android 14 or the emulator, plus a standalone self-update from v0.8.0. Done when every check matches v0.8.0, recorded in the PR.

## Workflow follow-up

- Archive the change after merge and validation; it has no spec delta, so archiving moves it to `changes/archive/` without touching `openspec/specs/`.
- `material3-tv-redesign` starts once this change is merged.
