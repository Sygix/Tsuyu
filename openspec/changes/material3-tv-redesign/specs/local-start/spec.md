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
- **THEN** the tile shows « En pause » or « Arrêté » as text, opens « Paramètres » › « Détails » with « Démarrer Tsuyu » focused, and starts nothing by itself

#### Scenario: Debugging disabled while paused
- **WHEN** the service is paused and USB debugging is off
- **THEN** Home, the « Pause » tile and « Détails » all report the pause, and « Reprendre » or « Démarrer Tsuyu » opens the Android settings instead of starting

### Requirement: Verified shell server lifecycle
Tsuyu SHALL launch only its packaged server with shell rights through authenticated local ADB. Running state SHALL require an authenticated, live manager connection reporting shell uid. Duplicate starts SHALL converge on one server; server death SHALL invalidate running state. A second launch that fails during handover SHALL NOT stop a server that can still reach Tsuyu.

#### Scenario: Launch succeeds
- **WHEN** authentication succeeds and the packaged server starts and returns a valid live manager connection
- **THEN** home shows running only after shell uid is verified

#### Scenario: User cancels startup
- **WHEN** the user presses « Annuler », or leaves Tsuyu from Home with Back, before completion
- **THEN** pending app-side startup work is cancelled and the next home observation reflects actual server state

#### Scenario: Another screen opens during startup
- **WHEN** the user opens « Aide », « Découvrir », « Applications » or « Paramètres » from Home while Tsuyu starts
- **THEN** the start goes on, « Activer » in « Au démarrage » waits for it instead of failing, and Home shows its actual state when the user returns

#### Scenario: Return from Android settings without debugging
- **WHEN** « Démarrer » or « Reprendre » opened the Android settings and the user returns without enabling debugging
- **THEN** Tsuyu forgets that request; enabling debugging later starts or resumes nothing until the user presses the action again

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
