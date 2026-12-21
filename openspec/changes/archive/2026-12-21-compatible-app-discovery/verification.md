# Compatible app discovery verification

## Status

All tasks are verified. The reference TV was unavailable; on 2026-12-21 the owner approved the Android TV emulator as a substitute for the reference TV for tasks 1.1 and 4.1. No physical TV was tested in this change.

## Fixture

Android TV emulator, owner-approved substitute for the reference TV: API 34 Google TV image (`sdk_google_atv_x86`, user build), 1080p TV profile with D-pad and the system Leanback keyboard, fresh data partition. Both release variants were built from `main` and signed with a disposable test key; they share the package, so each replaced the other in place. The Tsuyu service stayed stopped during every check.

The only HTTPS `VIEW`/`BROWSABLE` handler on the image is the framework browser stub (`com.android.tv.frameworkpackagestubs/.Stubs$BrowserStub`), which closes immediately. The missing-handler path was produced by disabling that package for the user and re-enabling it afterwards.

## Official feed

The canonical source is `sygix/tsuyu-compatible-apps`, read through the GitHub contents endpoint `https://api.github.com/repos/sygix/tsuyu-compatible-apps/contents/apps.json`. Its initial list contains eight apps, each with an emulator verification record in that repository: SygixOs, Applingo and Lounge (Personalization); Flicky, Fluffy, Universal Installer, Voyager and Prune (Tools).

The release build fetched this feed on the emulator through `GitHubCatalog`, the same reader used for community lists: the official source reported a successful refresh and the list showed all eight entries with their category, the official source attribution and `github.com` as destination.

## Results

| Check | Store build | Standalone build |
| --- | --- | --- |
| Home with the service stopped | Compatible apps present, no Updates entry | Compatible apps and Updates present |
| Official list | Eight entries, category in the list and details | Same list |
| Open the official page with a handler | The browser stub received the validated `https://github.com/...` destination; Tsuyu resumed on the entry with focus on « Open the official page » | Same |
| QR chosen deliberately with a handler | QR view, no activity start; the decoded QR equals the feed URL (`https://github.com/Gingerbreadfork/lounge`) | QR view; Back restored focus to « Show QR code » |
| Handler missing | « The page could not be opened on this TV. Use the QR code instead. », focus on « Show QR code »; the QR decoded to the same destination (`https://github.com/mlm-games/flicky`); Back returned to « Show QR code » | Not repeated |
| Back focus | QR → « Show QR code », details → the initiating entry, list → « Compatible apps » on Home | QR → « Show QR code » |
| Repository entry | The Leanback keyboard opened in the add form; a pasted `https://github.com/Sygix/Tsuyu` URL was accepted as input and the check reported the missing `apps.json` with an actionable message | Not repeated |

QR codes were decoded from emulator screenshots with ZXing. Readability with a phone camera in front of a TV screen and vendor browsers remain unverified on physical hardware.

## Automated checks

- `./gradlew test lint assembleRelease bundleStoreRelease` and `bash scripts/test-artifacts.sh` pass on `main`; the packaging check confirms the store APK and bundle contain no updater components or code.
- `openspec validate --all --strict` passes after archiving.
