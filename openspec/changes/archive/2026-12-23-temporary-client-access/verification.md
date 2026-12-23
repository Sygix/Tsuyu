# Temporary client access verification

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
| Request screen | Opened over the demo with « Deny » focused; left/right between « Deny » and « Choose duration » without wrapping, up/down stayed inside; the duration screen focused « Until the app disconnects », then « Until Tsuyu stops », then « Always allow » |
| Back | Back from durations returned focus to « Choose duration »; a second Back returned to the demo with denial and no recorded refusal (the next request opened the screen again) |
| Refusal | « Deny » returned denial; the demo then saw `shouldShowRequestPermissionRationale` true; « Allow a new request » in App access cleared it, and the next request after reattaching opened the screen |
| Until the app disconnects | `getUsers`, `newProcess` and both UserServices ran as uid 2000; App access listed « Access until disconnection » |
| Going Home | The demo process stayed alive; grant, daemon and child process remained |
| Two connections | With `DemoActivity2` in a second process, killing the main process ended its non-daemon service and child process but kept the grant and the daemon; the second process still ran `getUsers` |
| Last disconnect | Force-stopping the package stopped the daemon; App access showed no entry; the relaunched demo saw denial without refusal and could request again |
| Until Tsuyu stops | A daemon survived a force-stop of the demo; the relaunched demo saw granted access; App access listed « Access until Tsuyu stops » |
| Manual stop | Ended the temporary grant: after resume the demo saw denial and a new request opened |
| Compatible update | With the service running, a temporary grant was gone after the replacement restart, and a permanent grant was kept |
| Reboot | A temporary grant was gone after an unpaused reboot; a permanent grant was kept after a reboot and explicit start |
| Revoke | Revoking permanent access stopped the daemon and the demo app and removed the entry |

Each process instance attached with its own PID (successive demo processes used different PIDs), and grant expiry followed the death of the last attaching process within a few seconds.

## Not testable on the emulator

- PID reuse and a callback outliving its attaching process cannot be produced on demand; they are covered by unit tests only.
- Timing of process observation on the reference TV's firmware remains unverified on physical hardware.

## Automated checks

- `./gradlew test assembleRelease` passes on `main` (777 unit tests).
- OpenSpec verify: every requirement has implementation and tests; only tasks 1.1 and 4.1 were open.
