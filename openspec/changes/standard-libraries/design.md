# Design

## Context

See proposal.md for the motivation. Constraints that shape the approach:

- Users update from any published version, so state written by v0.2.0 and later must stay readable.
- The store build must contain no updater code. `scripts/check-artifacts.sh` looks for `fr/sygix/tsuyu/update/` classes and for the releases URL.
- Release builds go through R8.
- Several people implement the steps at once, so each step owns its files.

## Goals / Non-Goals

**Goals:** one implementation of each repeated mechanism; the platform's or a library's version where one exists; each step provable alone and revertible alone.

**Non-Goals:** forcing different rules into one helper. When two sites look alike but decide differently, they stay separate.

## Decisions

### 0. Files never edited

The files taken from Shizuku stay as they are: `AdbPacket.kt`, `AdbSession.kt`, `AdbKey.kt` in `:app`; `ClientService.kt`, `ConsentRequests.kt`, `UserServices.kt`, `ClientDelivery.kt`, `RemoteProcess.kt`, `UserServiceMain.kt` in `:server`; all of `:api`. AIDL files are not edited.

### 1. Legacy persistence keys are removed, not migrated

`started`, `attempts` and `outcome` were replaced by `ledger` during development. `PersistenceStore` first appears in the v0.1.0-alpha.3 tag, and that version already writes only `ledger` and `event`; the three keys are only read and removed. No published version wrote them. The implementer repeats this check over every tag and puts the result in the PR.

### 2. `attempt` has one rule

`attempt` is an `inline` function returning `Result<T>`, in `app/src/main/java/fr/sygix/tsuyu/Attempt.kt`. It catches `Exception`, not `Throwable`. It rethrows a `CancellationException` unless it is a `TimeoutCancellationException`. `inline` lets the block suspend.

The existing `BoundedIo.attempt` has another rule: after a timeout it also checks whether the caller itself was cancelled. Two helpers with one name would be a trap, so it is renamed `BoundedIo.tryCall`; its rule, its two callers and its tests are otherwise unchanged.

**Sites that change.** A site not listed here is not touched.

| File | Function |
|---|---|
| `UpdateController.kt` | `startupReady`, `serviceConnected`, the idle check before an automatic install, `cleanupPrepared`, `preconditions`, the staging file in `prepare`, `install`, `fetch` |
| `AndroidUpdateHost.kt` | in `install`: the server call and the abandoned session; `reconcileCommitTimeout` |
| `UpdateViewModel.kt` | `ready` |
| `PersistenceController.kt` | `startRoute` |
| `ActivationPolicy.kt` | `read` |
| `KeyRefreshRunner.kt` | `run` |
| `StartCoordinator.kt` | `refresh` |
| `AuthorizationRecordingLauncher.kt` | the saved authorization status |
| `TsuyuGraph.kt` | the key refresh scheduled at creation |
| `StoreCleanup.kt` | `run` |

**Sites that look similar and stay**, with the reason:

| Site | Reason |
|---|---|
| `AppLanguageGateway`, `KeyRefreshWorker`, `LocalAdbClient` | a timeout is rethrown too; `attempt` would hide it |
| `StartCoordinator.performStart`, `PersistenceController.operation`, `UpdateController.download` | work is done on cancellation |
| `StartCoordinator.start`, `ActivationPolicy.activate` (result), `UpdateController.downloadAutomatically` | the caller's cancellation is told apart from the child's |
| `ActivationPolicy.refresh`, `ActivationPolicy.activate` (admission), `RestartRunner` (outcome), `LanguageWriteBarrier.write`, `LocalAdbLauncher`, `PersistenceController.renewAuthorization` | other failures must pass through |
| `ActivationPolicy.pause` and `resume` | every failure is rethrown after the state is marked |
| `ManualService.stop` and `startLocked` | a dead server is handled before other failures, with its own recovery |
| `InstallerSubmission.handoff` | two nested catches around an update commit; the explicit form is easier to check |
| `RestartRunner.run` | early returns throughout, and the failure branches write to storage |
| `BootReceiver`, `PackageReplacementReceiver`, `onPause` in `ManualService` | everything is caught on purpose |
| `LanguageViewModel` | rewritten by the redesign |

*Alternative rejected:* `runCatching` followed by a rethrow. It also catches `Error`, and forgetting the rethrow breaks cancellation silently.

### 3. JSON for the update state and the releases only

**Scope.** `UpdateStore` and `Releases`. The other uses of `org.json` stay: the restart ledger and the store build's cleanup are a few lines each, `ConsentStorage` only checks that a text is an array, and the server has no serialization library. `CatalogFeed` keeps its hand-written checks, which reject what a serializer would accept.

**Oracle.** The v0.8.0 encoder and decoder of both files are copied into the test sources, with their licence header, and are never edited afterwards. Over one set of states, the tests assert both directions: what v0.8.0 writes, the new code reads as the same value; what the new code writes, v0.8.0 reads as the same value. The set has every optional field present and absent, which covers older versions too: v0.2.0–v0.4.0 only lack `observed` and `session`, v0.5.0 only lacks `session`. It also has the short `{"observed":N}` left by the store build. These tests run under Robolectric, because Android's encoder differs from the desktop one: it writes `/` as `\/`.

**Format.** One `Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false; coerceInputValues = true }`. `releases` stays a JSON string inside the update state.

**One mapping.** GitHub's answer and the stored releases go through the same type and the same mapping to `Release`, as today. `UpdateController.prepare` compares the stored offer with the fresh one by equality, so two mappings that differ in one field would report every update as withdrawn. A test on a captured GitHub answer, reduced to public fields, asserts `parse(encode(parse(x))) == parse(x)`.

**Fields.** Every field read today with an `opt…` call is nullable or has a default, so a missing one never makes the whole answer unreadable:

- in a release: `draft` (default true), `prerelease` (false), `tag_name`, `html_url`, `assets`;
- in an asset: `name`, `state`, `size` (−1), `digest`, `browser_download_url`;
- in the update state: all but the required fields of `pending` and `session`, which are read with `get…` today.

`result` and `targetVersion` stay plain strings: an unknown value written by another version must still be read. Named companion objects are avoided on serializable types; the library's own R8 rules cover the rest.

**Failure.** `GitHubReleases` catches `IllegalArgumentException`, the parent of `SerializationException`, as `CatalogFeed` does.

**Accepted differences.** They concern damaged values, which no published version writes and GitHub's API does not send:

| Value | Today | After |
|---|---|---|
| Object, list or text where a number or boolean is expected | default value, or that release skipped | whole text unreadable |
| Number or boolean where text is expected | converted to text | whole text unreadable |
| Fractional number for a whole-number field | truncated | whole text unreadable |
| `null` for a text field | the text "null" | missing |
| `pending` or `session` that is not an object | ignored | whole text unreadable |
| An entry of the release list, or of its assets, that is not an object | whole text unreadable | same |

An unreadable answer gives the existing « Réponse illisible »; unreadable stored state is handled as invalid JSON is today.

### 4. OkHttp for the update check and download

- **Clients:** a base client in `app/src/main/java/fr/sygix/tsuyu/GitHubHttp.kt` holds only what is common: automatic redirects off, for HTTP and HTTPS. It has **no call timeout**. Each use derives its own with `newBuilder()`, which shares connections and threads.

| Client | Call | Connect | Read | Retry |
|---|---|---|---|---|
| Catalog, as today | 12 s | 10 s | 10 s | off |
| Update check | none | 10 s | 10 s | on |
| Update download | none | 10 s | 15 s | on |

A call timeout covers the whole body. If updates inherited the catalog's 12 s, every slower download would fail and those users could no longer update from inside Tsuyu. `BoundedIo` already bounds both update calls. A unit test asserts every value of the table.

- **Retry:** Android's `HttpsURLConnection` tries a host's other addresses today; with the option off, OkHttp would stop at the first unreachable one.
- **Shared helper:** the `Accept` header, the bounded body read and the rate-limit headers. Each caller keeps its other headers and its own rule for what counts as a limit; step 7 changes the rule for updates. The helper is outside the `update` package and holds no releases URL, so the store check still passes.
- **Redirects:** followed by hand for the download, as today: five requests at most, HTTPS required at each hop. `HttpUrl.resolve` replaces `URL(base, location)`; a malformed or non-HTTP `Location` gives no address and is a network failure, as today. The check follows none: a 3xx stays a network failure.
- **Errors:** only `SocketTimeoutException` is a timeout, as today; other `IOException`s are network failures. The file is deleted on both.
- **Coroutine adapter:** `GitHubCatalog` keeps its own. OkHttp's `executeAsync` resumes when the headers arrive, so the body would be read outside the cancellation it is meant to cover.
- **`User-Agent`:** the download sends the same agent as the check.

The download has no direct test today, so tests of its current behavior come first. `AndroidUpdateFiles` first gets a parameter that opens a connection, so the tests can script one; the switch then replaces that parameter with a `Call.Factory`, and the scripted answers and assertions stay.

A broken updater cannot repair itself with an update. So before the release, a build of the final code updates itself on the emulator to a higher version served by a local copy of the GitHub API, on Android 9 and a recent image, once through a connection cut during the download. Both builds are signed with the same throwaway key. Sygix decided to publish no prerelease; what stays unproven is the behavior of a real TV.

### 5. Shared utilities

- `DataStore<Preferences>.transact { }` returns the block's value from inside `edit`. Used by `PersistenceStore.resume` and `reserve`, `UpdateStore.update`, and `CatalogStore.beginRefresh`, `replace` and `add`.
- `emptyOnCorruption`, one value for the stores that already restart from empty: language, updates, and the store build's cleanup. It is not added to the other stores (proposal, "Decided for a later change").
- `RestartEvents` builds both event names for `BootReceiver` and offers the boot count. `AndroidUpdateHost.boot()` keeps its default of 0, where the others fail if the count is missing.
- `toHexString()` in `UpdateInstaller`.
- `ManagerContract.Key` holds the keys exchanged with the manager provider. `INSTALL_STATUS` and `DIAGNOSTICS_TOTAL` do not pass through it: they move to a separate object, with the same values. `ServerControl` builds `PersistenceWire` with named arguments, since adjacent fields share a type.

Precompiling the remaining inline patterns was dropped: they run once per launch or check, so there is nothing to gain.

### 6. Server connection recovery

**`ManagerLink.reconnect`** calls the package check with cancellation on timeout. That check can call `exitProcess(0)`, whose shutdown hooks release the clients' resources. In AOSP (`Runtime.exit`, checked for Android 9 and the main branch) an interrupt during the hook wait is swallowed and the process ends at once. The call uses `cancelOnTimeout = false`, as `publish` already does. The check before `publish` stays, because it keeps the server from sending its binder to a replaced package.

**`ServerHandoff.accept`** ends the process on any exception, so a second launch that gives up kills the server and every client. The three phases are separated:

| Phase | On failure |
|---|---|
| Read the request, including peer credentials and timeout setup | log, close this connection, wait for the next |
| Publish to Tsuyu | exit 1, as today |
| Write the answer, close the connection | log, wait for the next |

Only `IOException` is tolerated in the first and third phase. A failure of `accept()` itself still exits 1.

*Why a failed publication must exit.* `ServerBroker.prepare()` stores a new generation before the second launch starts, and Tsuyu refuses any other one. A server that did not publish the new generation can never reconnect once Tsuyu's process dies. Exiting lets the next launch start a clean server.

The same applies, more mildly, to a request that was never read: the server keeps its live connection to Tsuyu, but if Tsuyu's process then dies before another launch, the three reconnections are refused and the server exits. That is no worse than today, where it exits at once.

*Remaining case.* A launch can give up before its request is read, and the user can start another one. If the server then reads the old request, Tsuyu refuses its generation, the publication fails and the server exits, as today. It needs both a busy accept loop and a newer generation, and the next launch starts clean, so it is left as it is.

**Waiting for the answer.** The second launch waits 5 s, but a publication can take 15 s: the call to Tsuyu, the package check and the reload of the access list each have a 5 s deadline. The wait becomes 20 s. It stays below the launch script's own limit of about 25 s. The server keeps its 5 s limit for reading a request. *Trade-off:* a second launch towards a frozen server fails after 20 s instead of 5; one towards a server that exits still fails at once.

**`ServerControl.installUpdate` and `installVerifiedUpdate`** check the caller before they take ownership of the received file, so a refused call leaves it open until garbage collection. The file is closed in every case.

### 7. GitHub secondary rate limit

GitHub documents secondary limits as 403 or 429, optionally with `Retry-After`. The update check treats 403 as a limit only when the remaining quota is 0, so the retry time is lost. It takes the rule catalogs already have, and the rule moves into the shared helper. The order for the retry time is unchanged: `Retry-After`, then the reset time, then one hour.

The stored time is capped at 24 hours from now, the interval between automatic checks. Without a cap, one wrong header could stop automatic checks for good.
A stored time more than 24 hours away, left by an older version or a clock change, is ignored. A successful read clears the stored time, since GitHub answers again.

The release read before an automatic download follows the same rule: `automatic()` does not send it while a retry time applies, and a limit on that read is stored too. It also sends nothing more after a check that failed for any reason: a 403 without either header can be a secondary limit, but looks like any other refusal. A check that was not due, so not sent, does not stop the run. Manual checks and updates still send their request.

### 8. Test audit

**Goal: one test per behavior that a user or a client app would notice.** Each test is judged by the question "which behavior is lost if this fails?".

| Case | Decision |
|---|---|
| No such behavior: it checks Kotlin, a library, a getter, a fixture, or how the code is written | remove |
| Another test already fails for the same defect | keep the clearer one, remove the other |
| Several tests vary one input of the same behavior | merge into one |
| Security boundary or concurrency | stays, unless another test, named in the PR, asserts the same rule |
| Only proof of a spec scenario | stays |
| Will be deleted by the redesign | not sorted; if it is the only proof of a rule that outlives its screen, that rule first gets a pure test |

The tests that go with the redesign are the Compose navigation and rendering tests, `FocusCharacterizationTest` and `NavigationEventsTest`. One exception is removed now, `aStartRouteReadAcrossRecreationOpensPersistenceOnce`: it polls for up to ten seconds and may fail at random. `DiscoveryIdentityTest` is a security rule that the redesign ports.

**A test earns its place by failing.** The audit breaks the production line that a test claims to protect and notes which tests fail. A test that no such change makes fail is rewritten or removed; a rule that no test notices gets one first. The mutations are chosen by hand, grouped so that one Gradle run settles several, and never committed.

**Coverage** is measured before and after. About 80 % of the useful code is an indication, not a target: no test is added only to raise it.

**Grouped cases.** Several settings or values of one rule share one test, and its failure names the case.

**No flaky test.** A test controls its threads, clock and shared state. Its cause is fixed; it is never rerun, given a longer limit or retried to pass.

*Alternatives rejected:* PIT. It needs a separate plugin for Kotlin, its Robolectric class loader problem (PIT issue 744) makes good tests look useless, and only a third of the classes run without Robolectric. Also its Android Gradle plugin (0.3.0, experimental), mutflow (no Android modules) and mutant-kraken (one Gradle build per defect).

This replaces group 6 of `code-refactor`: only the two ViewModel tests are worth moving.

## Order and parallel work

| Step | Files it owns | Risk | Starts after |
|---|---|---|---|
| 1 | `app/build.gradle.kts`, version catalog, `PersistenceStore`, `CatalogStore`, `code-refactor` documents | low | `code-refactor` |
| 2 | the sites of §2, `BoundedIo` and its two callers | medium: cancellation | `code-refactor` |
| 3 | `UpdateStore`, `Releases` | **high: stored data** | `code-refactor` |
| 4 | `ReleaseSource`, `UpdateFiles`, `GitHubCatalog`, `StandaloneDistribution` | **high: updates** | `code-refactor` |
| 5 | the stores, `BootReceiver`, `RestartEvents`, `AndroidUpdateHost`, `UpdateInstaller`, `ManagerContract`, `ServerControl` | low | 1, 2, 3, 4, 6 |
| 6 | `ManagerLink`, `ServerHandoff`, `ServerControl` | medium: server lifetime | `code-refactor` |
| 7 | rate-limit rule in `ReleaseSource`, `GitHubHttp`, `GitHubCatalog` | low | 4 |
| 8 | tests only | medium: lost cover | all others |

- **First:** 1, 2, 3, 4 and 6 at once. **Then:** 7 as soon as 4 is merged, and 5; they share no file. **Last:** 8.
- **Known overlaps:** steps 3 and 4 both touch the parse line and its `catch` in `ReleaseSource.kt`, and `ReleasesTest`; the second to merge rebases. Steps 1 and 3 change separate lines of the build files.
- **Shared machine:** builds and the emulator are shared, and one emulator runs at a time. Only steps 3, 4 and 6 need it before the final run.

## Risks / Trade-offs

- **[Users can no longer update]** → no call timeout on the update clients, asserted by a test; a download slower than 12 s on the emulator; an update from inside the final build on the emulator before a stable release.
- **[Stored state becomes unreadable]** → the v0.8.0 oracle in both directions, and an update from v0.8.0 with saved state on the emulator.
- **[R8 removes a serializer]** → the emulator check of step 3 uses a release build.
- **[A site's cancellation rule changes unnoticed]** → the lists of §2 are the reference, and existing tests pass unchanged.
- **[OkHttp behaves differently on Android 9]** → the step 4 check runs on API 28 and on a recent image.
- **[A server that should restart stays up]** → publication failures still exit, with a test.
- **[The audit removes a useful test]** → one line of justification per removed test, removals in their own commits.

## Migration Plan

Each step ships alone and can be reverted alone. Step 3 writes what v0.8.0 can read, so reverting it needs no data migration. Reverting step 4 also reverts step 7.
