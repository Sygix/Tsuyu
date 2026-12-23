# Manual service stop verification

## Status

Tasks 1.1 and 4.1 are verified. The reference TV was unavailable; on 2026-12-21 the owner approved the Android TV emulator as a substitute for the reference TV. No physical TV was tested in this change.

## Fixture

Android TV emulator, owner-approved substitute for the reference TV: API 34 Google TV image (`sdk_google_atv_x86`, user build), 1080p TV profile with D-pad, fresh data partition. The standalone and store release variants were built from `main` (v0.8.0) and signed with a disposable test key; they share the package, so each replaced the other in place. The emulator has no firmware that sets the legacy adb TCP port, so `adb tcpip 5555` was run after each boot to stand in for it. The image has no vendor `AUTO_START` app-op, so Tsuyu reported the manufacturer permission as unverified.

Clients:

- the upstream Shizuku API demo (`rikka.shizuku.demo`, API 13.1.6), built from source. The NDK sample was replaced by a Java string so the build needs no NDK, and three buttons were added: a daemon UserService bind/unbind under its own tag, and a `newProcess` that runs `sleep`. Everything else is upstream, including `DemoActivity2` in a second process;
- a fixture that requests `API_V23` and whose `<package>.shizuku` provider accepts `sendBinder` without attaching.

Process ownership and UIDs were read with `ps`, and client observations from the demo (`pingBinder()`, `checkSelfPermission()`, listener results).

## Results

| Check | Result |
| --- | --- |
| Confirmation | « Stop Tsuyu » is secondary on Home; the confirmation focuses « Keep running », left/right do not wrap; Back or « Keep running » returns focus to « Stop Tsuyu » with the same server still live |
| Confirmed stop | Home showed « Service stopped » and « Paused until you start Tsuyu » with focus on « Start ». The shell server, the demo's daemon and non-daemon UserServices and its `newProcess` child all exited; the demo's dead listener fired with `pingBinder()` false. `adb_enabled` stayed 1 |
| Reboot while paused (twice) | `BootReceiver` ran, no shell server started during the following minute and the demo stayed « Waiting for binder ». An unpaused reboot under the same conditions restarted the server automatically, as a control |
| Store replacement while paused | Installing the store build over the standalone build delivered `PackageReplacementReceiver`; no server started; Home stayed paused |
| Standalone replacement while paused | Installing the standalone build back delivered the same receiver; no server started |
| Unpaused replacement (control) | With the service running, a same-signature replacement restarted the server within about 20 s and the demo regained a binder |
| Explicit resume | After a paused reboot, « Start » started one shell server without a new key prompt; the demo received a new binder with `pingBinder()` true, a temporary-only grant was gone (`checkSelfPermission()` denied, a new request opened) and a permanent grant was kept (`checkSelfPermission()` granted) |
| In-app update committed before the stop | On 2026-12-23, Android 9 TV emulator, release builds signed with a disposable key and a local copy of the GitHub API. The package copier was frozen after the commit to keep the window open. The confirmed stop removed the server and saved the pause before the replacement finished. No server started in the 45 s after it; Home showed « Service stopped », « Updated to 0.8.3 » and « Paused until you start Tsuyu ». « Start » then started the new version without an Android prompt, and the demo worked again |

## Not testable on the emulator

- Vendor `AUTO_START` boot delivery and the firmware adb TCP port at boot remain specific to the reference TV.

## Automated checks

- `./gradlew test assembleRelease` passes on `main` (777 unit tests).
- OpenSpec verify: every requirement has implementation and tests; no task is open.
