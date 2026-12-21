# Design

## Context

Both Tsuyu variants share Home. Standalone's updater has a QR renderer, but its GitHub release protocol and installation code are separate concerns. GitHub's [repository contents API](https://docs.github.com/en/rest/repos/contents#get-repository-content) resolves a path against a repository's default branch without a token for public content.

## Goals / Non-Goals

Use one public feed contract for the official and community lists. Keep fetching, caching and external navigation in the unprivileged manager. No APK handling, provider integration, download permission or new server API.

## Decisions

- Accept a GitHub repository identifier (`owner/repo` or its plain `https://github.com/owner/repo` URL). Normalize case for identity and reject extra paths, query/fragment, credentials and other hosts. Resolve `apps.json` using the unauthenticated GitHub contents API on the default branch. Require an inline file response with supported encoding and valid JSON; reject redirected fetches, directories and responses identifying a submodule. GitHub can resolve a symlink to a regular file in the same repository; validate those returned bytes exactly as file content. Do not use any download URL from a response. Apply finite time and body limits and bound the number of sources.
- Feed version 1 is a UTF-8 JSON object with `schemaVersion: 1` and `apps: []`. Each record has `packageName`, `name`, `summary` (what the app does), `url` (official app store listing or project landing page) and exactly one `category` identifier (`tools` or `personalization`). Require non-empty, bounded plain-text fields, a unique valid package name within each source and normalized HTTPS page URLs with a valid host and no credentials. Display categories with localized labels. Exclude direct APK links and execute no content from a feed. Keep duplicate apps in their separate source contexts; community lists cannot replace first-party metadata or claim first-party verification.
- Fetch uncached sources on screen entry; refresh cached sources on explicit request. Atomically replace one valid snapshot, including its timestamp, per source. Keep a valid empty snapshot and stale/unavailable status distinct. Discard in-flight results for removed sources or superseded refreshes. Source management and cache operate on the selected repository only; nothing is sent to destination domains unless the user opens a link in an external app.
- Open only an HTTPS page via a normal `ACTION_VIEW` intent. Give every entry a separate QR action regardless of handler availability; if opening fails or no handler is available, direct focus to the QR action. Render the same validated page locally without launching a handler. Reuse the generic QR implementation in shared code without including updater logic in the store build. Show source and destination domain first; the official repository verifies source entries, while community destinations are link claims by their publisher and never presented as Tsuyu endorsements.
- Keep the official feed in a dedicated repository with one canonical identifier configured in the app. Document the schema there and include evidence for each official entry: app version, Android version, remote or D-pad usability and the tested feature using Tsuyu. An Android TV device or emulator can provide that evidence. SygixOs is the initial candidate based on existing compatibility verification. Record the evidence before publishing an entry; do not seed from phone-only Shizuku lists.

## Risks / Trade-offs

- [GitHub rate limit or unavailable Internet] → Preserve valid cached lists, make errors per source and keep refresh explicit. No network use from Home or automatic background work.
- [Community metadata or links are misleading] → Show publisher and destination; treat content as plain text and leave external viewing to Android. Never pass a source's URL to installation code or grant access from it.
- [Official feed not yet published] → Develop and verify with local fixtures; final acceptance requires a public official feed URL and working, evidenced initial content. Repository creation/publication is a separate operator action.
