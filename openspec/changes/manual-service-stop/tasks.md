# Tasks

## 1. Reference baseline

- [x] 1.1 Before code, exercise the existing authenticated exit and cleanup on the reference TV using the Shizuku API demo: capture binder death, owned process and UserService exit, and verify that normal startup recovers without changing debugging. Document any discrepancy before relying on the hook. Verified on the Android TV emulator, owner-approved substitute for the reference TV: confirmed shutdown ended the server, the demo's daemon and non-daemon UserServices and its `newProcess` child; the demo observed binder death with `pingBinder()` false; explicit start recovered without a new key prompt and `adb_enabled` stayed unchanged (see `verification.md`).

## 2. Lifecycle and persistence

- [x] 2.1 Coordinate confirmed shutdown and explicit startup, reusing verified readiness and the manager shutdown path. Test refusal, missing/replaced binder, deadline, repeated commands and process death with no false stopped state.
- [x] 2.2 Persist the manual pause independently of auto-start configuration and apply it at background startup and key-refresh execution boundaries. Test legacy data, boot/update, queued or in-flight work, read/write failures and resume after verified explicit startup; no old event may relaunch the service.
- [x] 2.3 Coordinate recording the pause with standalone installer commit and preserve existing package-replacement cleanup. Test that a pause before commit blocks installation, that a committed installation completing after a pause does not relaunch the service, and that ordinary unpaused standalone updates still restart. Verify that even with a ready, idle service and an eligible release, a saved auto-update opt-out prevents silent download and installation.

## 3. TV controls

- [x] 3.1 Before UI implementation, update the existing « Tsuyu · Material 3 TV » Penpot file with the Home stop action, confirmation, stopping and recovery states, and the manual pause status on Home and in persistence settings. Show initial and restored D-pad focus, and share the board links and exported TV previews.
- [x] 3.2 Add Home confirmation/recovery and persistence pause status with five-language resources and test tags. Add Compose D-pad tests at `@Config(qualifiers = "w960dp-h540dp-xhdpi")` for focus, Back, pending stop, return from another screen and disappearing actions. Document pause, debugging and restart behavior in the README.

## 4. Integration

- [ ] 4.1 Run `./gradlew test` and the OpenSpec verify workflow. Build with `./gradlew assembleRelease` and validate on the reference TV: stop, demo process/UserService cleanup and binder death, reboot while paused, a standalone update completing after PackageInstaller commit and manual pause, compatible store replacement while paused, and explicit resume with new binder and durable access. `./gradlew test` and `assembleRelease` pass. Verified on the Android TV emulator, owner-approved substitute for the reference TV: stop, process/UserService cleanup and binder death, two reboots while paused, store and standalone replacement while paused, and explicit resume with a new binder and durable access pass. Still open: the in-app standalone update whose PackageInstaller commit precedes a manual pause needs a release signed with the installed key and the real TV (see `verification.md`).

## Workflow follow-up

- Apply repository license headers to new files and update `NOTICE` if adding code from a new origin. After implementation merge and TV validation, archive after `consent-and-persistence-controls` and `multi-store-distribution` and validate strictly.
