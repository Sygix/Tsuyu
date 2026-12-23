# Design

## Context

See proposal.md for motivation. Baseline: main at `12c2bc1` (v0.8.0).

The original structure was one activity and one ViewModel, a pure presenter, three boundary interfaces and a short `TsuyuGraph`. Today:

- **Object construction is scattered.** `TsuyuGraph` builds the start and persistence objects, but `RestartWorker` builds `RestartRunner`, `KeyRefreshWorker` builds `KeyRefreshRunner` and its own `BoundedIo`, `DiscoveryActivity` builds `CatalogStore` and `GitHubCatalog`, and `BoundedIo()` defaults appear in `StartCoordinator`, `PersistenceController`, `RestartRunner`, `KeyRefreshRunner`, `AccessViewModel`, `DiagnosticsViewModel`, `LanguageWriteBarrier`, `UpdateController`, `AndroidUpdateHost` and `StandaloneDistribution`. The graph spells most types with fully qualified names.
- **Seven ViewModel factory call sites**, one per activity plus `LocalizedActivity`'s language model; `MainActivity`'s factory also calls `distribution.homeCreated()`.
- **Routing in activities:** `MainActivity.handleAction` (lines 62–113) decides the start route, records the return focus and opens sub-screens; `PersistenceActivity` (36–40) and `DiagnosticsActivity` (45–49) do the same for their actions.
- **Four focus-fallback algorithms:** `FocusPolicy.restore` in `HomeViewModel.kt:58-60`, `AccessViewModel.fallback` (327–333), `DiagnosticsViewModel.restore` (204–211) and the inline block in `DiscoveryViewModel.changeSources` (328–336).
- **Discovery logic in composables:** `DiscoveryScreen` receives the ViewModel and chooses between `load()` and `confirm()` from `storageUnavailable`.
- **Three refreshes at cold start:** `MainActivity.kt:40` (the server flow's current value calls `model.resume()`), 41–45 (the persistence flow's current value calls `persistenceController.refresh()`) and 129 (`onResume` calls both).
- **The update QR code is encoded during composition** (`UpdateActivity.kt:80`); Discovery already encodes on `Dispatchers.Default`.
- **Server:** `ServerMain.run` is 160 lines mixing argument checks, the second-launch handoff, the manager link and the accept loop, with its own `ThreadPoolExecutor` next to `Deadline`. The manager authority, its method names, the shell uid `2000` and the `100000` per-user range are literals across both modules. `ServerControl` takes nullable collaborators with `null` defaults and repeats `enforceManager()` in every method. The persistence snapshot bundle keys are literals on both sides.

## Goals / Non-Goals

**Goals:**
- Every step ships a working app that passes `./gradlew test lint assembleRelease bundleStoreRelease` and `scripts/check-artifacts.sh`.
- Each refactor is covered by a test that exists before the move, so equal behavior is shown, not assumed.
- Leave the redesign a graph, helpers, events and pure tests it can build on.

**Non-Goals:**
- See proposal.md, Non-goals. In particular nothing from the redesign's UI rewrite: no host activity, `Navigator`, `TsuyuScaffold`, component, theme token or typed screen state, and the Compose layout tests stay until the redesign deletes them.

## Decisions

### 0. Excluded files

These files are taken from Shizuku and carry the "Modified by Sygix from …" header. They are not refactored, reformatted or moved, and the literals they hold stay literals:

- `:app`: `adb/AdbPacket.kt`, `adb/AdbSession.kt`, `adb/AdbKey.kt`;
- `:server`: `ClientService.kt`, `ConsentRequests.kt`, `UserServices.kt`, `ClientDelivery.kt`, `RemoteProcess.kt`, `UserServiceMain.kt`;
- the whole `:api` module.

Other code may call them with new arguments only where their existing signatures already allow it. The AIDL files are not edited; the legacy manager methods `confirm`, `revoke`, `resetRefusal` and `installUpdate` stay, as `multi-store-distribution` decided.

### 1. One graph, one shared `BoundedIo` for the start path and the update host (P1)

`TsuyuGraph` becomes the only place that builds long-lived objects: the I/O pools, `RestartRunner`, `KeyRefreshRunner` (with the adb client it uses), `CatalogStore` and `GitHubCatalog`. Workers and activities read them from the graph, and the standalone distribution, built by `createDistribution(context, graph)`, takes the graph's pools instead of creating its own. Every `= BoundedIo()` default parameter goes away, so a missed construction fails to compile.

Today each feature has its own two-thread pool with a two-task queue, and a full pool fails fast with `Failure.BUSY`. The shared `io` replaces two of them: the graph's own, used by the start path, manual stop and persistence, and the one behind `AndroidUpdateHost`'s calls to the server. `BoundedIo` takes explicit `threads` and `queue` parameters, and `io` has 4 threads and 4 queued tasks, the sum of the two pools it replaces, so everything they could hold together still fits without `Failure.BUSY`. Three threads are not enough: an installation holds one for up to 180 s and needs a second for its commit checks, and a key renewal can hold a third for up to 125 s while a start or a refresh must still run. `AndroidUpdateHost.commitIo` stays a separate graph-owned instance named `updateCommitIo`: the commit handoff must run while the install call holds its worker. `LanguageWriteBarrier` also keeps its own instance: it is a process-wide barrier held by `AppLanguageGateway`'s companion and serializes platform locale writes independently of the graph.

**Isolation rule:** work that does not depend on the server, and the start path that recovers it, must not share threads with other features' calls that can hang on the server. A timeout cannot interrupt a binder transaction, so when the server stops answering without dying, each call to it keeps its thread until the server answers or dies, and a full pool times out everything else on it. The graph therefore also provides, each with 2 threads and 2 queued tasks as before this change:

- `updateIo` for `UpdateController`'s release check, download and local reads.
- `workerIo` for `RestartRunner`'s settings read and all of `KeyRefreshRunner`, adb client included.
- `screenIo()`, a new instance for each `AccessViewModel` and `DiagnosticsViewModel`. One instance shared by every visit would let calls stuck from an earlier visit block the next one, which today starts with free threads.

The start path, manual stop and persistence share `io` with their own server calls, as they already did. A start or a stop checks that the server is ready before doing anything else to it, so a frozen server times them out in any case, and they recover when it answers or dies. The update host's calls are the one exception to the rule: they depend on the server and join that pool, because the update mutex runs them one at a time, apart from the commit checks and the readiness check behind the update buttons.

The graph's fully qualified names become imports; nothing else in it changes.

Alternative considered: a single pool for everything. It is simpler, but a frozen server then breaks the update check, the key refresh and the automatic restart, which work today.

### 2. `attempt`, `tsuyuViewModel` and `RestartEvents.now` (P2)

- `suspend fun <T> BoundedIo.attempt(timeout: Long, cancel: () -> Unit = {}, block: () -> T): Result<T>` wraps `call`. A timeout and any exception become `Result.failure`; a `CancellationException` that is not a timeout is rethrown, and so is the caller's own cancellation when it comes with a timeout. `AccessViewModel` and `DiagnosticsViewModel` use it, each through a private `bounded` that logs the failure and keeps its own mapping to UI state. `LanguageViewModel` and `UpdateViewModel` keep their `try`/`catch`: they call suspending functions of the language gateway and the update host, not `io.call`. Coordinators keep `call`: they already have tests and exceptions are their contract.
- `inline fun <reified VM : ViewModel> ComponentActivity.tsuyuViewModel(crossinline create: (TsuyuGraph) -> VM): VM` passes `TsuyuGraph.get(application)` to `create`. It is built on `activityViewModel { }`, which holds the only `viewModelFactory { initializer { … } }`; `LocalizedActivity` calls that one directly, because its language model needs no graph. The lambda keeps any side effect the old factory had, such as `distribution.homeCreated()`, so it still runs once per ViewModel creation.
- `RestartEvents.now(context, event)` reads `BOOT_COUNT` and the package's `lastUpdateTime` and calls the existing pure `RestartEvents.current`. The graph and `RestartWorker` use it; `current` and its tests are unchanged.

### 3. One `FocusPolicy.neighbour` (P3)

```
fun <T> neighbour(wanted: T?, before: List<T>, after: List<T>, fallback: () -> T): T
```

If `wanted` is in `after`, it is kept. If it is in `before`, the result is the first later item of `before` still in `after`, else the nearest earlier one, else `fallback()`. Otherwise the result is `fallback()`. No wrap-around. The result is nullable only where the caller's `T` is, as in Access (`T = Int?`). `FocusPolicy` lives in its own file, `ui/FocusPolicy.kt`.

The call sites differ at the edges, and those differences stay at the call site, not in the policy:

- Home and Persistence, which shared `FocusPolicy.restore`: `before = emptyList()`, `fallback = { controls.first().id }`.
- Access: an unknown `wanted` falls back to the first uid, a known one with no neighbour to `null`; the call site's `fallback` tells them apart with `wanted in previous`.
- Diagnostics: `REFRESH` and `BACK` are always kept; the call site returns them before calling, and its `fallback` gives the first row for an unknown id, or `REFRESH` when the list is empty or a known id has no neighbour left.
- Discovery: the call site keeps its guard (only when the focused entry disappeared from the list page) and passes `fallback = { mainAction }`.

Characterization tests pin each old function's outputs first, including empty lists, a missing first and last item and an unknown id; they must pass unchanged once each site uses `neighbour`. `FocusPolicy` gets its own pure test class. The redesign's focus groups reuse this policy.

### 4. One-shot navigation events (P4)

`HomeViewModel`, `PersistenceViewModel` and `DiagnosticsViewModel` expose `val events: Flow<XxxEvent>` backed by `Channel(Channel.BUFFERED).receiveAsFlow()`. The activity collects them under `repeatOnLifecycle(STARTED)` and only performs the Android call: `startActivity`, `finish`, `setResult`, `distribution.openUpdates`, or `SettingsNavigation.open`. Decisions move into the ViewModel:

- Home: the start route (`persistenceController.startRoute()`), recording the return focus before a sub-screen opens (today `model.act(action)` runs first, and it still does), the `RETURN` finish and the persistence entry flag.
- Persistence: `RESUME_HOME` (open Home with `SHOW_START`, then finish) and `SETTINGS`.
- Diagnostics: `START` (result `START_RECOVERY`, then finish) and `ACCESS` (open access from diagnostics).

A buffered channel keeps an event emitted while the activity is stopped until it is collected once; it is never replayed after a configuration change.

`HomeViewModel` takes all its collaborators as required parameters and a non-null `ManualService`. The `manual?.start() ?: run { coordinator.start() … }` fallback and the `MutableStateFlow` defaults go away; tests get a fixture builder that supplies fakes. `AccessUi.presentation` becomes `by lazy(LazyThreadSafetyMode.NONE)` in the class body, so it stays out of `equals` and is built only when read. `CatalogSource.entries` becomes a value computed once in the class body.

### 5. Discovery screen with callbacks (P5)

`DiscoveryScreen(ui, actions, openPage, back)` takes a `DiscoveryActions` interface that `DiscoveryViewModel` implements, so the activity and `DiscoveryNavigationTest` keep passing the ViewModel. The confirm button always calls `actions.confirm()`; the ViewModel retries the storage read instead when its own `storageUnavailable` state is set, as `refresh()` already does.

`identitySeen` stays in the details composable's `remember`: whether the publisher identity has been fully visible is a layout fact, and `remember` already gives it the right lifetime (one page and entry, forgotten on recreation). In the ViewModel, that lifetime would have to be rebuilt by hand, and « Open » would read the value one recomposition late.

### 6. Tests (P6)

Not done in this change: `standard-libraries` replaces this section with its tasks 8.2 (the two ViewModel tests move) and 8.3 (pure tests for the rules that outlive their screen). The original plan was:

Package moves, no content change: `ui/AccessNavigationTest` and `ui/AccessViewModelTest` to `access/`, `ui/DiagnosticsNavigationTest` and `ui/DiagnosticsViewModelTest` to `diagnostics/`, `ui/PersistenceNavigationTest` to `persistence/`.

The redesign deletes the Compose layout tests with the old screens. Before that, each focus or state policy they assert (initial focus per state, safe defaults such as refusal on consent and keeping the current policy on persistence, fallback after removal, Back targets) gets a pure counterpart on the presenter or ViewModel state. The Compose tests stay unchanged in this change. The PR lists each asserted policy and the pure test that now covers it.

### 7. One refresh per resume, QR off the main thread (P7)

The checked specs bind when state is read, not how often. `local-start` requires current state after a reboot and on return from settings; `tv-navigation` requires focus restoration on return from settings or a sub-screen; `boot-persistence` and `self-update` require focus on return from their explanation and settings. All are met by one refresh on resume.

- `onResume` stays the single trigger for `model.resume()` and `persistenceController.refresh()`.
- The server collector ignores a server that is the flow's current value; a later one still calls `resume()`. `null` always calls `died()`, even as the current value, so a server lost while Home was closed is not shown running before the refresh.
- The persistence-state collector passes every value to `PersistenceController.storageChanged`, which inspects again only when the value differs from the one last inspected successfully. After a failed inspection, or one that ended in the `ERROR` phase, the next value is always inspected. The `catch` path still refreshes.
- The settings observer registered in `onStart` is unchanged: Android does not call it at registration.

A Robolectric test drives `MainActivity` through a cold start and counts one coordinator refresh and one persistence refresh; a later server change, persistence change and resume each add exactly one.

The update screen encodes its QR code with a `rememberQrBitmap(content, size)` helper in `ui/QrCode.kt`, which uses `produceState` and `Dispatchers.Default`. The non-focusable area keeps its size from the start and the code appears in it once encoded, so the layout does not move. A new page never shows the previous page's code. The redesign's `QrImage` builds on this helper.

### 8. Manager contract and `ServerControl` (S1, S2)

`:ipc` gets `ManagerContract`: `AUTHORITY = "fr.sygix.tsuyu.manager"`, `SHELL_UID = 2000`, `userIdOf(uid)` with its private 100,000 range, and two nested objects. `Method` has one constant per manager method (`sendServer`, `readAccess`, `writeAccess`, `attachUserService`, `requestEnded`, `accessChanged`, `compatibilityFailure`, `compatibilitySuccess`). `Key` has the keys exchanged with the provider, plus `status` of an install result and `total` of a diagnostics page, which do not go through it. It is used by Tsuyu-authored files only: in `:app`, `ManagerProvider`, `ServerBroker`, `TsuyuGraph`, `LocalAdbLauncher`, `ManualService`, `DiagnosticsViewModel` and `AndroidUpdateHost`; in `:server`, `ProviderBridge`, `ManagerStorage`, `ServerMain`, `ServerGraph`, `ServerHandoff`, `ServerControl`, `ProcessSupervisor`, `ProcessSession`, `ClientCatalog`, `ClientDiagnostics`, `ClientRevocations` and `ClientIdentity`. The excluded files keep their literals. The manifest keeps its literal authority; a test asserts it equals `ManagerContract.AUTHORITY`.

`ServerControl` gets `private inline fun <T> asManager(block: () -> T): T` (enforce the manager uid, then run), and `asManagerCleared { }` for the methods that also clear the calling identity. Collaborators become non-null constructor parameters without defaults. Server tests build it through a `serverControl(...)` fixture with fakes, so a test states only what it uses.

### 9. Split `ServerMain.run` (S3)

- `ServerArgs.parse(args)`: APK path, token, generation and user id, with the current checks and precompiled patterns. Pure and unit-tested, including every rejected input.
- `ServerHandoff`: socket name, claiming the socket or handing the new generation to the running server (connect, 5 s timeout, shell-uid peer check, `TSUYU_READY_` on success), and the accept loop that validates token and next generation.
- `ManagerLink`: publishing the binder, the manager death link, the 250 ms reconnect, three attempts then exit, the package reconcile before each publish.
- `ServerGraph`: the collaborators, built in the current order. Its two side effects, registering the package observer and adding the shutdown hook, sit in one `init` block.
- `ServerMain.run` keeps the orchestration order exactly: shell uid check, args, hidden API, handoff or claim, system context, collaborators, first publish, delivery start, accept thread, `TSUYU_READY_`, main loop.

The ad-hoc `ThreadPoolExecutor` goes away: each `executor.submit { }.get(5, SECONDS)` becomes `deadline.call(Deadline.Use.LIFECYCLE) { }`, with the same 5 s timeout. The resulting exception type changes from `TimeoutException` to `IllegalStateException`; every caller catches both as `Throwable` or `Exception`, so the outcome (log and retry, or `TSUYU_FAILED_` and exit 1) is unchanged. Three rules keep today's behavior:

- **Own pool.** `LIFECYCLE` is separate from `SYSTEM`, which manager events, client lookups, client stops and the consent screen share. A timeout does not free a thread stuck in a binder call, so a few stuck `SYSTEM` calls would otherwise time out every reconnection and make the server exit.
- **One call is not cancelled on timeout.** The package check that follows a publication uses `cancelOnTimeout = false`. It can call `exitProcess(0)`, and `Runtime.exit` stops waiting for a shutdown hook when its thread is interrupted, which would cut client cleanup short.
- **The `Deadline` is closed after a handoff.** `ServerHandoff` takes the `Deadline` created at the start of `run`, so `LocalSocketConnection.connect(socket, name, deadline)` no longer builds its own. `run` closes it when the running server took over; otherwise its idle worker would keep the second process alive for 30 s.

This step is high risk, so it is a task group on its own with emulator or TV checks: first start, second launch while running, app update while running, and killing the manager process.

### 10. Small server cleanups (S4)

- `ClientIdentity.packageObservation`: one single-flight registration instead of three nested `observing` checks. Behavior is pinned first: registered once, a concurrent caller returns the current state without waiting or reporting failure, a failure is reported and retried on the next call, an interrupt propagates.
- The Kotlin standard library's `ByteArray.toHexString()` (lowercase by default) in `ServerMain.socketName` and for the signing digests in `ClientIdentity`, instead of formatting each byte by hand.
- Regexes compiled once as constants in `ServerArgs`, `ProcessSupervisor` and `PersistenceControl`.
- `AccessAuthority.rationale()` has no production caller; it is removed with its test assertion. `allowed(uid)` has none either; the tests that use it go through `decision(uid)`, which production calls.
- `UpdateInstaller.abandonSession` becomes required: production always passes it, so the `pm install-abandon` fallback never runs.
- The cleanup after `Looper.loop()` in `ServerMain.run` is removed: the main looper cannot quit, and every exit goes through `exitProcess`.
- `DiagnosticsChanges.isRegistered` scans the list before `register`. It is removed only if the AOSP source of `RemoteCallbackList.register` for every supported API level (28 to the compile SDK) shows that registering an already registered binder is idempotent and returns `true`. The task records the checked source; if any level differs, the scan stays.

### 11. `PersistenceWire` (S5)

`:ipc` gets `data class PersistenceWire(uid: Preparation, pkg: Preparation, expiry: Long?, ready: Boolean, schedulable: Boolean)` with `toBundle()` and `fromBundle(bundle)`, using today's keys `uid`, `package`, `expiry`, `ready`, `schedulable`, `Preparation.decode` for unknown values and an absent `expiry` for `null`. `ServerControl` writes it; `PersistenceController` and `AndroidUpdateHost` read it. The AIDL keeps returning `Bundle`, so an older or newer server stays compatible. A golden test asserts the exact key set and values against a bundle built the old way.

## Risks / Trade-offs

- [A shared pool changes saturation behavior] → `io` has the threads and queue of the two pools it replaces, everything else is isolated per §1, and tests fill `io` or hang the server while a start, an update check, both background runners and a new visit to Access and Diagnostics must still complete.
- [Navigation events lost or duplicated across lifecycle] → Buffered channel, collected under `STARTED`; Robolectric tests recreate and stop the activity between emit and collect.
- [Skipping a flow's first value misses a real change between `onCreate` and `onResume`] → `onResume` reads the current state anyway, so the change is still shown; the counting test covers it.
- [ServerMain split breaks start, handoff, update or reconnect] → Separate task group, pure tests for args and link, and emulator or TV checks of all four paths before the group is done.
- [A behavior change slips in under "refactor"] → Characterization tests land before each move; any behavior delta found stops the task and goes to Sygix, not into this change.
- [The redesign rebases on moved code] → This change lands first and the redesign's first task group requires it merged.

## Migration Plan

Each task group is one or more commits that keep main releasable; any group can be reverted on its own. No stored data, preference, wire format or AIDL changes, so there is no data migration and an update or a downgrade between builds before and after this change keeps working, including a server started by one build and reached by the other.
