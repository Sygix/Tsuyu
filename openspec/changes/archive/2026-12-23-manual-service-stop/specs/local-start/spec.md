## ADDED Requirements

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
