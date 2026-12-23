# Standard libraries, shared helpers and a test audit

## Why

`code-refactor` gave the code a clear structure, but parts of it still hand-write what the project's libraries already do: JSON encoding with `org.json`, HTTPS with `HttpsURLConnection` next to OkHttp, the same coroutine try/catch in some twenty places, the same DataStore transaction in six. The review of that code also found small defects already present in v0.8.0. Fixing both now, then sorting the tests, gives `material3-tv-redesign` a clean base.

## What Changes

Steps 1 to 5 change no behavior, except the download's `User-Agent` in step 4. Each step is one PR.

1. **App leftovers:** remove the unused `lifecycle-viewmodel-compose` dependency, the test-only `CatalogStorage.read()` and the migration of three persistence keys that no published version ever wrote; correct the `code-refactor` documents that no longer match the code.
2. **One `attempt`:** a shared helper replaces the try/catch that turns a failure or a timeout into a value and lets cancellation through. Only the sites listed in design.md change.
3. **Generated JSON serializers** for the update state and the GitHub releases. State already stored on users' TVs is still read, checked against the v0.8.0 encoder and decoder kept in the tests.
4. **OkHttp for updates:** the update check and download use the same transport as the catalogs. Downloads now send Tsuyu's own `User-Agent` instead of Android's default one, which names the device model and Android version.
5. **Shared utilities:** one DataStore transaction, one corruption handler, one reader for boot count and update time, one hex format, and a tidier manager contract.
6. **Server connection recovery (behavior):** a second launch that disconnects no longer kills the running server, it waits long enough for that server to answer, and a slow package check no longer cuts the server's cleanup short. An update file received from a refused caller is closed.
7. **GitHub secondary rate limit (behavior):** a limit announced only by `Retry-After` is stored as a rate limit with its retry time, not as a network failure. A retry time is never more than 24 hours away, and it also holds back the release read before an automatic download. A successful read clears it, and an automatic run stops when its check fails.
8. **Test audit, last:** keep one test per behavior that a user or a client app would notice, add the missing ones, merge or remove the others, and do the two test moves postponed by `code-refactor`.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `local-start`: a failed handover leaves the running server up; cleanup completes when the server exits during a manager reconnection.
- `self-update`: the rate-limit scenario of "Release discovery" states which responses count as a limit and caps the retry time; "Update checks" applies it to the read before an automatic download and stops an automatic run whose check failed.

## Impact

- **Code:** `:app` stores, update, discovery transport, start and persistence code in all source sets; `ManagerLink`, `ServerHandoff`, `ServerControl` and `UpdateInstaller` in `:server`; `ManagerContract` in `:ipc`; tests of `:app` and `:server`.
- **Dependencies:** no new runtime library: kotlinx-serialization-json and OkHttp are already in the app. New at build time: the kotlinx.serialization compiler plugin (Apache-2.0), at the Kotlin version. One dependency is removed. Mutation testing adds nothing to the build.
- **Untouched:** AIDL, `:api`, the files taken from Shizuku listed in design.md, strings, manifests, permissions, the `org.json` code of the restart ledger, the store build's cleanup and the access list and the catalog's strict feed validation.
- **Depends on:** `code-refactor` merged.
- **Archive order:** after `multi-store-distribution`, whose text of "Release discovery" the delta here extends.
- **Shared with `material3-tv-redesign`:** both add the serialization compiler plugin; whichever lands second finds it present.

## Non-goals

- **Work of `material3-tv-redesign`:** screens, components, navigation and the language code. This includes the Discovery details page whose « Ouvrir la page officielle » stays closed when the identity block is taller than the screen: that change already specifies it.
- **Defects that only the real TV can show**, such as the language read timing out at first launch.
- **Code taken from Shizuku**, and the split of `ClientService.kt`.
- **A target number** of lines or tests, a coverage threshold, or mutation testing in the build or in CI.
- **New libraries for dependency injection, HTTP or mocking.**

## Decided for a later change

- **Corrupted storage:** today, if the file behind automatic startup, app authorizations or added catalogs is damaged, Tsuyu fails until its data is cleared; with damaged authorizations the server cannot start at all. Each of these files will restart from empty on its own, as updates and language already do. Automatic startup is then off, every app asks again, and added catalogs are lost; an empty restart never grants access. This changes behavior, so it gets its own change after step 5.
