# Tasks

## 1. Reference baseline

- [x] 1.1 Before code, use the Shizuku API demo on the reference TV to verify process observation independently of callback death: compare authenticated attaching UID/PID, app backgrounding, process death and later reattachment. Record the evidence that distinguishes process instances and whether the supported observation path can be relied on; include a daemon UserService and distinguish going Home from actual disconnect. Verified on the Android TV emulator, owner-approved substitute for the reference TV: each demo process instance attached with its own PID; going Home kept the process, its connection and the grant; killing one of two demo processes kept the connection grant and the daemon UserService; killing the last process expired the grant and stopped the daemon (see `verification.md`).

## 2. Server authorization

- [x] 2.1 Implement both in-memory lifetimes and explicit manager decisions, reusing verified group identity and effective authorization. Test exact request-code callbacks, failed/stale requests, denied/refused/persisted access, shared UID, identity change, reattachment and server restart without temporary persistence.
- [x] 2.2 Enforce expiry, revoke and owned-resource cleanup through per-UID lifecycle coordination. Test last of multiple connections, the attaching process dying while its callback remains live, PID reuse, late death and observation failure, plus concurrent grants/expiry and partial cleanup failure. Assert daemon destruction on connection-grant expiry, daemon survival on ordinary disconnect with an effective grant, and denial and a new request after expiry.

## 3. TV permission and access UI

- [x] 3.1 Before UI implementation, update the existing « Tsuyu · Material 3 TV » Penpot file with the two-step consent flow, the three durations, and temporary grant status and revocation in the access list. Show initial and restored D-pad focus, including when a request or focused row expires, and share the board links and exported TV previews.
- [x] 3.2 Add duration selection and accurate list status in five languages with test tags. Use Compose D-pad tests at `@Config(qualifiers = "w960dp-h540dp-xhdpi")` for refusal focus, both Back paths, three choices and focus fallback when a request or access row expires. Document duration and actual disconnect in the README.

## 4. Integration

- [x] 4.1 Run `./gradlew test`, OpenSpec verify and `./gradlew assembleRelease`. On the reference TV, use the upstream demo to check both lifetimes through real `requestPermission`, attachment/death and process/UserService operations. Verify that a daemon survives ordinary disconnect with a still-effective grant but is stopped on the last connection's expiry, and that reboot and compatible update preserve only durable decisions. Verified on the Android TV emulator, owner-approved substitute for the reference TV with the upstream demo: both durations through a real `requestPermission`, process and UserService operations, daemon survival on ordinary disconnect and stop on last-connection expiry, and only the permanent decision kept across reboot and compatible update (see `verification.md`).

## Workflow follow-up

- Keep repository license headers and upstream provenance, updating `NOTICE` only for a new origin. After implementation merge and TV validation, archive after `consent-and-persistence-controls` and `android9-compatibility` and validate strictly.
