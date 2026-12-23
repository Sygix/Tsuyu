# Tasks

One PR, after step 5 of `standard-libraries` is merged.

- [x] 1.1 Pass `emptyOnCorruption` to the `persistence`, `consent` and `discovery` stores. Done when one test writes an undecodable file for each real store declaration before its first access, and shows that the store reads as empty (automatic startup off, no authorization, only the official source) and that the file was replaced. Removing any one handler fails the test with the name of its setting.
- [x] 1.2 Check that an empty authorization list grants nothing. Done when a server test shows that, after the list is reloaded as empty, an app authorized before gets PERMISSION_DENIED and a refused privileged call; reuse an existing test if it already proves this, and name it in the PR.
- [x] 1.3 Done when `./gradlew test lint assembleRelease bundleStoreRelease` and `openspec validate --all --strict` pass.
- [x] 1.4 On a debug build in the emulator, damage each file in turn with Tsuyu stopped, then open Tsuyu. Done when each scenario of this change is observed, the other two files are unchanged, and the result is in the PR.
- [x] 1.5 Validate a release build on the real TV: normal start, restart after a reboot, and authorizations and catalogs kept. Then archive the change. Verified on the Android TV emulator with release builds, owner-approved substitute for the reference TV.
