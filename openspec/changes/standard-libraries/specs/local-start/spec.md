# Spec Delta

## MODIFIED Requirements

### Requirement: Verified shell server lifecycle
Tsuyu SHALL launch only its packaged server with shell rights through authenticated local ADB. Running state SHALL require an authenticated, live manager connection reporting shell uid. Duplicate starts SHALL converge on one server; server death SHALL invalidate running state. A second launch that fails during handover SHALL NOT stop a server that can still reach Tsuyu.

#### Scenario: Launch succeeds
- **WHEN** authentication succeeds and the packaged server starts and returns a valid live manager connection
- **THEN** home shows running only after shell uid is verified

#### Scenario: User cancels startup
- **WHEN** the user leaves the startup flow before completion
- **THEN** pending app-side startup work is cancelled and the next home observation reflects actual server state

#### Scenario: Launch facilities missing
- **WHEN** the executable, packaged server or manager connection facility is unavailable
- **THEN** Tsuyu shows a launch-specific error with retry instructions instead of running

#### Scenario: Launch deadline exceeded
- **WHEN** the server does not establish a valid manager connection within the launch deadline
- **THEN** Tsuyu releases app-side resources and offers retry without starting duplicate live servers; it identifies a launch timeout rather than suggesting authorization failed after successful authentication

#### Scenario: Concurrent requests and death
- **WHEN** two starts overlap or the live server dies
- **THEN** starts are serialized and a death notification changes running state to stopped with a start action

#### Scenario: Manual restart after reboot
- **WHEN** a TV reboot terminates the server
- **THEN** P1 exposes a manual start action; automatic reboot restart is owned by `boot-persistence` in P3

#### Scenario: Second launch disconnects during handover
- **WHEN** a second launch closes its connection, sends an unreadable request or stops waiting before the running server has answered
- **THEN** the failure is logged, the running server and its connected apps continue, and the next launch can still be handed over to it

#### Scenario: Slow handover
- **WHEN** the running server is still publishing itself to Tsuyu within the deadlines of its own steps
- **THEN** the second launch waits for the answer and startup succeeds

#### Scenario: Handover cannot reach Tsuyu
- **WHEN** a valid second launch is received but the running server cannot publish itself to Tsuyu
- **THEN** the running server exits so that the next launch starts a new one

### Requirement: Manager package lifecycle
The running server SHALL exit when Tsuyu is replaced or removed, releasing owned resources and invalidating its manager binder. The private ADB key SHALL survive same-signature updates; removal SHALL NOT leave an orphan server using a removed APK. Automatic restart after replacement belongs to `boot-persistence`.

#### Scenario: Same-signature update while running
- **WHEN** Tsuyu is replaced by an update signed with the same key
- **THEN** the old server exits and its binder dies, app-private key storage survives and a subsequent launch uses the current installed APK

#### Scenario: Uninstall while running
- **WHEN** Tsuyu is uninstalled while the server is running
- **THEN** the server exits rather than remaining privileged with a removed manager package

#### Scenario: Unconfirmed or failed update
- **WHEN** the user refuses an update or installation fails without replacing the package
- **THEN** the existing server and private key are not changed by Tsuyu

#### Scenario: Package observation unavailable or timed out
- **WHEN** required package lifecycle observation cannot be established or bounded reconciliation fails
- **THEN** launch fails or the server exits with a lifecycle-specific diagnostic instead of running without replacement/removal protection

#### Scenario: Updated package after reboot
- **WHEN** Tsuyu starts after an update and TV reboot
- **THEN** startup resolves the current installed APK and reuses the surviving private key rather than retaining the old classpath

#### Scenario: Slow package check while Tsuyu is reconnected
- **WHEN** Tsuyu's process died because the package was replaced or removed, and the check made before reconnecting outlasts its deadline
- **THEN** the server still finishes releasing the resources of its connected apps before it exits
