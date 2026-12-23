# local-start Specification

## Purpose

Enable a shell-uid service locally from an Android TV remote, with private-key authentication and an honest, recoverable startup state.

## Requirements

### Requirement: Guided debugging setup
Tsuyu SHALL guide users to enable developer options and USB debugging, detect completion and explain in French that the port remains open on the local network but only authorized devices can connect. It SHALL offer no close-port action.

#### Scenario: Setup succeeds
- **WHEN** the user enables USB debugging and returns from settings
- **THEN** setup detects the enabled state and advances to local authentication without requiring wireless pairing

#### Scenario: User declines debugging
- **WHEN** the user returns without enabling USB debugging
- **THEN** setup remains incomplete and offers to reopen settings without changing debugging itself

#### Scenario: Settings unavailable
- **WHEN** the device cannot open the developer settings screen or expose its state
- **THEN** Tsuyu gives manual French instructions and distinguishes an unknown state from disabled debugging

#### Scenario: Settings check times out
- **WHEN** a settings check exceeds its deadline
- **THEN** Tsuyu stops waiting and offers retry or manual setup instructions

#### Scenario: Setup after reboot
- **WHEN** the app opens after a TV reboot
- **THEN** it reads current debugging and server state rather than displaying the pre-reboot running state

### Requirement: Private local ADB authentication
Tsuyu SHALL discover and validate a local legacy TCP ADB endpoint and authenticate with its own persistent, app-private RSA key. It SHALL bound connection and authentication waits, reject malformed protocol input and never expose keys or accept a TLS pairing flow.

#### Scenario: Previously accepted key
- **WHEN** the local daemon recognizes Tsuyu's key
- **THEN** authentication succeeds without a new system confirmation

#### Scenario: Unknown key accepted
- **WHEN** the daemon requests a public key and the user selects “Always allow” and accepts on the system screen
- **THEN** Tsuyu completes authentication with the same private key and proceeds to launch

#### Scenario: Authorization refused or dismissed
- **WHEN** the user refuses or dismisses the system key prompt
- **THEN** Tsuyu never reports authentication success and offers retry after the rejection or bounded wait ends

#### Scenario: No supported endpoint
- **WHEN** debugging is enabled but discovery finds no usable legacy TCP endpoint, or the endpoint requests TLS
- **THEN** Tsuyu explains that v1 requires local TCP debugging, offers a recheck and does not claim certainty about unavailable device information

#### Scenario: Authentication timeout or bad packet
- **WHEN** connection, prompt waiting or packet validation fails
- **THEN** the connection closes, no launch occurs and a distinct French recovery instruction is shown

#### Scenario: Key reuse after reboot
- **WHEN** the TV reboots and the user starts Tsuyu again
- **THEN** the existing app-private key is reused; if authorization has expired, Tsuyu returns to the system confirmation step

#### Scenario: Key reuse after debugging is re-enabled
- **WHEN** the user re-enables debugging after it terminated the server and starts Tsuyu again
- **THEN** Tsuyu reuses the existing private key and retained authorization without requiring revocation or reinstallation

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

### Requirement: Detached server survival
Tsuyu SHALL launch its server in a new session, with redirected standard streams and no hang-up dependency on the launch stream. It SHALL wait for deterministic server readiness before releasing the launch shell. Closing the ADB connection SHALL NOT terminate an already running server. Tsuyu SHALL tell users to keep debugging enabled during use because disabling it can terminate the server through the device's adbd cgroup policy.

#### Scenario: Launch connection closes
- **WHEN** Tsuyu closes its ADB connection after verifying launch
- **THEN** the shell server continues running and its manager binder remains live

#### Scenario: Debugging disabled while running
- **WHEN** the user disables debugging while the server is running
- **THEN** Tsuyu observes actual server liveness, invalidates running state if the server dies and offers debugging setup followed by manual start with the stored key; it never re-enables debugging automatically or promises server survival

#### Scenario: Detachment unavailable or timed out
- **WHEN** session detachment, redirection or its launch verification is unavailable or exceeds its deadline
- **THEN** Tsuyu reports a startup failure instead of claiming durable running state

#### Scenario: Reboot ends detached server
- **WHEN** the TV reboots
- **THEN** the detached process dies and restart follows the phase-specific startup contract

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

### Requirement: Damaged private key
When the stored private key is empty, larger than 4096 bytes, not decodable as an RSA key or does not match public exponent 65537, Tsuyu SHALL replace it with a new one, saved before use. The new key SHALL give no access until the user accepts the system prompt. When the key cannot be read or checked for any other reason, Tsuyu SHALL keep the file and report a key error with a retry. Other stored data SHALL be kept.

#### Scenario: Start with a damaged key
- **WHEN** the user starts Tsuyu with a damaged key and accepts “Always allow” on the system prompt
- **THEN** the service starts, and later starts reuse the new key without another prompt

#### Scenario: User refuses the new key
- **WHEN** the user refuses or ignores the system prompt for the new key
- **THEN** the service does not start, and a retry asks again with the same new key

#### Scenario: Key temporarily unreadable
- **WHEN** reading the key fails with an I/O error or no RSA provider is available
- **THEN** the file is unchanged, the key error offers a retry without asking for a reinstall, and a later start that can read the key needs no new authorization

#### Scenario: New key cannot be saved
- **WHEN** the key is damaged and the new one cannot be written
- **THEN** the key error is shown and no system prompt opens

#### Scenario: Loading times out
- **WHEN** creating the new key exceeds the loading deadline
- **THEN** the start reports a timeout, and all later attempts use one single saved key

#### Scenario: Reboot after the replacement
- **WHEN** the TV reboots after the new key was authorized
- **THEN** Tsuyu reuses it without a new authorization

### Requirement: Explicit service shutdown and resume
Home SHALL offer « Arrêter Tsuyu » while the service is verified running. The action SHALL ask for confirmation, explain the interruption to connected apps and use the authenticated manager connection to stop the service. Tsuyu SHALL report a verified stop only after shutdown is observed, then offer « Démarrer » or the required setup recovery. Automatic behavior follows `boot-persistence`.

#### Scenario: Confirmed stop
- **WHEN** the user confirms shutdown of a running service
- **THEN** Home shows shutdown in progress, reports stopped after verified termination, and offers the start action; the client's `Shizuku.addBinderDeadListener` observes binder death, `Shizuku.pingBinder()` becomes false and owned remote processes and UserServices are stopped

#### Scenario: User keeps the service running
- **WHEN** the user chooses the initially focused keep-running action or presses Back from the confirmation
- **THEN** focus returns to « Arrêter Tsuyu » if present, there is no change to restart policy, and the same live binder remains available

#### Scenario: Server disappears under the action
- **WHEN** the server dies while the stop action or confirmation is focused
- **THEN** the stale action cannot succeed against a different server; Home reconciles the actual state and moves focus to the current main action

#### Scenario: Shutdown cannot be verified
- **WHEN** the shutdown control is unavailable or shutdown exceeds its bounded deadline
- **THEN** Tsuyu explains what could not be verified and offers retry or status recovery; it does not report a stopped service on the basis of an acknowledgement or timeout alone

#### Scenario: Repeated or overlapping action
- **WHEN** the user activates stop repeatedly or an automatic start competes with a confirmed stop
- **THEN** there is one bounded shutdown operation, Home does not offer a conflicting start while it is pending and no competing launch can undo the committed stop

#### Scenario: Manual restart after a reboot
- **WHEN** the user starts a manually stopped service after a reboot, reauthorizing ADB if required
- **THEN** the normal startup path verifies one live shell server; clients receive a new binder, `Shizuku.pingBinder()` becomes true after delivery and `checkSelfPermission()` reflects their current consent, including any preserved durable decision

#### Scenario: Remote navigation
- **WHEN** the stop action or its confirmation is shown, or Home is restored after leaving a sub-screen or another app
- **THEN** the stop action is secondary on Home, confirmation initially focuses keeping the service running, directions follow visible actions without wrapping, and returning restores the initiating action or the current main action
