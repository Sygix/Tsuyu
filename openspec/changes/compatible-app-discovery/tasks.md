# Tasks

## 1. Reference baseline

- [ ] 1.1 Before code, check HTTPS intent handling, QR readability and repository entry using the reference TV's remote/IME. Record the failure path when an HTTPS handler is missing and verify that ordinary Back returns from an installed handler where available.

## 2. Source management and offline data

- [x] 2.1 Implement the bounded GitHub reader and versioned feed validation. Test public repository input, encoded data and schema bounds, invalid destinations, unsupported response, missing content, timeout and rate limit; document the feed contract for contributors.
- [x] 2.2 Implement per-source cache and explicit add/remove/refresh. Verify with fixtures that restarting the manager offline retains valid snapshots, malformed responses do not replace them, valid empty is distinct from failure, and a late response cannot restore a removed source.
- [ ] 2.3 Verify the canonical public official endpoint and an evidenced initial list before shipping, using the same reader as for community lists. Run implementation tests with a fixture endpoint until the independently authorized publication is available; keep this task open until the real source passes.

## 3. TV presentation

- [x] 3.1 Before UI implementation, update the existing « Tsuyu · Material 3 TV » Penpot file with the discovery list, app details, official and community source management, and separate link and QR actions. Show offline and invalid-source states, the QR fallback and D-pad focus on entry and return, and share the board links and exported TV previews.
- [x] 3.2 Add Home discovery, entry details, source form and link/QR actions, with five-language resources and test tags. Test focus restoration, Back, removal/offline, invalid input, QR with a handler available (no external launch) and the missing-handler fallback with Compose at `@Config(qualifiers = "w960dp-h540dp-xhdpi")`. Update the README and any user-facing network disclosure to include discovery requests on both builds.
- [x] 3.3 Update the Discovery mockups with category labels. Test that the category appears in the list and details in the current app language and that a fetched list without a supported category leaves any valid saved copy intact.

## 4. Integration

- [ ] 4.1 Run `./gradlew test`, OpenSpec verify and `./gradlew assembleRelease`. On the reference TV, with the service stopped, test opening a link, deliberately choosing QR while a handler is available, and QR fallback without a handler. Check both builds and reuse the packaging check to ensure the store build has no updater.

## Workflow follow-up

- Use repository license headers and update `NOTICE` if adding code from a new origin. After implementation merge and TV validation, archive and validate strictly.
