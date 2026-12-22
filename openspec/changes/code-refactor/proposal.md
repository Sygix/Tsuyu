# Code refactor before the redesign

## Why

Feature after feature, the app and server code drifted from the original structure: objects are built outside `TsuyuGraph`, a separate `BoundedIo` pool per feature, a ViewModel factory in every activity, routing inside activities, four focus-fallback algorithms, logic in the Discovery composables and a 160-line `ServerMain.run`. The Material 3 TV redesign (`material3-tv-redesign`) rewrites the UI on top of this code. Removing the duplication first, with no behavior change, keeps that rewrite small and lets a regression be traced either to the refactor or to the redesign, never to both.

## What Changes

App (`:app`), each step shipping a working app:

- **P1 – Graph and dead resources:** remove the unused strings `access_revoke_effect`, `access_revoke_named` and `diagnostics_allowed` in all five languages; replace the graph's fully qualified names with imports; build the `BoundedIo` pools (one shared by the start path and the update host, separate ones for work a frozen server must not block), the workers' runners, `CatalogStore` and `GitHubCatalog` in `TsuyuGraph` only.
- **P2 – Shared helpers:** `BoundedIo.attempt(timeout): Result<T>` at the ViewModel boundaries, one `tsuyuViewModel { graph -> }` helper instead of the seven factory call sites, `RestartEvents.now(context)` instead of the inline boot-count and update-time reads.
- **P3 – One focus policy:** `FocusPolicy.neighbour(wanted, before, after, fallback)` with pure tests replaces the four fallback algorithms in Home, Access, Diagnostics and Discovery.
- **P4 – Routing out of activities:** Home, Persistence and Diagnostics emit one-shot navigation events from their ViewModels; `HomeViewModel` loses its test-only defaults and the null-`manual` path; `AccessUi.presentation` becomes lazy; `CatalogSource.entries` is stored instead of rebuilt.
- **P5 – Discovery logic out of composables:** the Discovery screen takes a `DiscoveryActions` interface instead of the ViewModel; the storage-unavailable decision moves into the ViewModel.
- **P6 – Tests:** five misplaced tests move to their feature packages; the focus and state policy assertions held by Compose layout tests are copied into pure tests so they survive the redesign's screen rewrite.
- **P7 – Work per resume:** one state refresh per resume instead of three at cold start; the update QR code is encoded off the main thread.

Server and IPC (`:server`, `:ipc`), never touching the files taken from Shizuku:

- **S1 – Manager contract:** a `ManagerContract` in `:ipc` holds the manager authority, the manager method names, `SHELL_UID` and `userIdOf(uid)`.
- **S2 – ServerControl:** an `asManager { }` helper, non-null collaborators and a test fixture builder.
- **S3 – ServerMain split:** `ServerArgs`, `ServerHandoff`, `ManagerLink` and `ServerGraph`, using `Deadline` instead of the ad-hoc executor.
- **S4 – Small server cleanups:** simpler `ClientIdentity.packageObservation`, no new `Deadline` in `LocalSocketConnection.connect`, the standard library for hex output, precompiled regexes, no code that production never reaches (`AccessAuthority.rationale()` and `allowed()`, the `pm install-abandon` fallback, the cleanup after `Looper.loop()`), and `DiagnosticsChanges.isRegistered` removed only if the platform's `RemoteCallbackList.register` already makes it redundant.
- **S5 – Persistence wire type:** a typed `PersistenceWire` in `:ipc` with the same keys and wire format.

No user-visible behavior, string, stored data, AIDL method or wire format changes. The change declares `skip_specs: true`: it modifies no requirement.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

None. The refactor must keep every requirement of `local-start`, `boot-persistence`, `self-update`, `client-access`, `compatible-app-discovery`, `tv-navigation`, `shizuku-api` and `android-compatibility`, and of the open changes, exactly as written. P7 was checked against `local-start`, `boot-persistence`, `self-update` and `tv-navigation`: they require the state to be re-read on open, on return from settings or a sub-screen and after a reboot, but they bind no refresh count, so one refresh per resume keeps them.

## Impact

- **Code:** `:app` graph, ViewModels, activities, Discovery screen and tests; `:server` `ServerMain`, `ServerControl`, `ClientIdentity`, `LocalSocketConnection`, `AccessAuthority`, `ClientDiagnostics` and the Tsuyu-authored files that read the manager authority, the shell uid or the persistence bundle; new `ManagerContract` and `PersistenceWire` in `:ipc`.
- **Untouched:** `:api`, the files taken from Shizuku listed in design.md, the AIDL interfaces (including the legacy manager methods `confirm`, `revoke`, `resetRefusal` and `installUpdate`), resources other than the three unused strings, manifests, the Gradle setup and the release scripts.
- **Depends on:** nothing new. It lands after the open changes awaiting TV validation (`manual-service-stop`, `temporary-client-access`, `client-connection-diagnostics`) are validated on the emulator, so a regression can be traced to its cause. With no spec delta, it adds no archive-order constraint.
- **Followed by:** `material3-tv-redesign` (PR #59), whose first task group requires this change merged.

## Non-goals

- **The UI rewrite belongs to `material3-tv-redesign`:** the single host activity, `Navigator`, `TsuyuScaffold`, the components, typed per-screen state replacing `Action`, `Control` and `ScreenUi`, the theme tokens, the language check in the host and the deletion of the Compose layout tests.
- **No behavior change and no new feature:** no new string, setting, operation, permission or storage.
- **Code taken from Shizuku:** not refactored; splitting `ClientService.kt` is deferred to a later change.
- **Legacy manager AIDL methods:** kept, as decided in `multi-store-distribution`.
- **Modules:** the four existing modules stay; no dependency-injection or navigation library.
