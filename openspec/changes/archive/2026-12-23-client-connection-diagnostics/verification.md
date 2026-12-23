# Client connection diagnostics verification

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
| No candidate | « No apps requesting the Shizuku API were detected in this profile. » with « Refresh » |
| First detection | After installing both clients and refreshing, both were listed before either process had run: « Delivery to the app: Couldn’t verify », « No confirmed connection », « No decision yet » |
| Provider call without attachment | Once the fixture's process started, Tsuyu called its provider (`sendBinder` with the binder extra); diagnostics showed « Delivery observed » and « No confirmed connection » |
| Attachment | After the demo attached, it showed « Delivery observed » and « App connection confirmed », with access still « No decision yet » |
| Refusal | « Refused », with « Open app access » leading to the refused entry and « Allow a new request » |
| Stopped service | « Tsuyu must be running to check apps. » with focus on « Go to service startup », which returned to Home focused on « Start » |
| Reconnect | After a paused reboot and explicit start, the demo showed delivery and connection from the new server and « Permanent access »; the fixture showed a new delivery from that server |
| Focus | The list and detail follow visible order; Back from details restored the initiating row, Back from the list restored « Connection diagnostics » on Home, and returning from App access restored « Open app access » |

## Not testable on the emulator

- Shared-UID groups: no shared-UID client pair was available; covered by unit tests only.
- Delivery and attachment timing with other client SDKs and the reference TV's firmware remain unverified on physical hardware.

## Automated checks

- `./gradlew test assembleRelease` passes on `main` (777 unit tests).
- OpenSpec verify: every requirement has implementation and tests; only tasks 1.1 and 4.1 were open.
