## MODIFIED Requirements

### Requirement: Explicit service shutdown and resume
While the service is verified running, the home « Pause » tile, the « Paramètres » « Pause » tile and « Détails » SHALL offer « Arrêter Tsuyu ». It SHALL ask for confirmation, explain the interruption to connected apps and stop the service through the authenticated manager connection. Tsuyu SHALL report a stop only after shutdown is observed, then offer « Reprendre » on the home hero, or the required setup recovery. Automatic behavior follows `boot-persistence`.

#### Scenario: Confirmed stop
- **WHEN** the user confirms shutdown of a running service
- **THEN** the hero shows shutdown in progress, reports the pause after verified termination and offers « Reprendre »; the client's `Shizuku.addBinderDeadListener` observes binder death, `Shizuku.pingBinder()` becomes false and owned remote processes and UserServices are stopped

#### Scenario: User keeps the service running
- **WHEN** the user chooses the initially focused « Laisser actif » or presses Back from the confirmation
- **THEN** focus returns to the « Pause » tile or « Arrêter Tsuyu » action that opened it, there is no change to restart policy, and the same live binder remains available

#### Scenario: Server disappears under the action
- **WHEN** the server dies while the stop action or confirmation is focused
- **THEN** the stale action cannot succeed against a different server; Home reconciles the actual state and moves focus to the hero's current main action

#### Scenario: Shutdown cannot be verified
- **WHEN** the shutdown control is unavailable or shutdown exceeds its bounded deadline
- **THEN** Tsuyu explains what could not be verified and offers « Vérifier l'état » or retry; it does not report a stopped service on the basis of an acknowledgement or timeout alone

#### Scenario: Repeated or overlapping action
- **WHEN** the user activates stop repeatedly or an automatic start competes with a confirmed stop
- **THEN** there is one bounded shutdown operation, no screen offers a conflicting start while it is pending and no competing launch can undo the committed stop

#### Scenario: Manual restart after a reboot
- **WHEN** the user activates « Reprendre » on a manually stopped service after a reboot, reauthorizing ADB if required
- **THEN** the normal startup path verifies one live shell server; clients receive a new binder, `Shizuku.pingBinder()` becomes true after delivery and `checkSelfPermission()` reflects their current consent, including any preserved durable decision

#### Scenario: Remote navigation
- **WHEN** the stop action or its confirmation is shown, or the user returns to Home or « Paramètres » from another screen or app
- **THEN** « Arrêter Tsuyu » is never the initial focus of Home, the confirmation initially focuses « Laisser actif », directions follow visible actions without wrapping, and returning restores the initiating tile or action, or the current main action

#### Scenario: Pause tile while paused or stopped
- **WHEN** the service is paused or stopped and the user activates a « Pause » tile
- **THEN** the tile shows « En pause » or « Désactivé » as text, opens « Paramètres » › « Détails » with « Démarrer » or « Reprendre » focused, and starts nothing by itself
