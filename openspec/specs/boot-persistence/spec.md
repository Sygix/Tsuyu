# boot-persistence Specification

## Purpose
Prepare supported TVs for a consented, bounded shell-service restart after boot and expose persistence readiness and recovery honestly.

## Requirements

### Requirement: Consented persistence preparation
Tsuyu SHALL explain persistence mutations before applying them and display verified outcomes afterwards. The first successful shell start SHALL grant supported vendor AUTO_START in both uid and package modes through manager-authenticated operations, independently reading both back. Readiness SHALL require both modes to be allow when supported, not merely a running server.

#### Scenario: First setup succeeds
- **WHEN** the user enables Tsuyu after seeing the persistence explanation and the shell server grants and verifies required auto-start access
- **THEN** home separately reports running state and verified boot preparation

#### Scenario: User declines setup
- **WHEN** the user leaves the persistence explanation without enabling its preparation
- **THEN** Tsuyu applies no persistence mutation and does not claim reboot readiness

#### Scenario: Vendor operation missing
- **WHEN** the platform does not recognize the vendor auto-start operation
- **THEN** Tsuyu distinguishes an absent vendor gate from an operation failure, continues standard boot scheduling and does not claim vendor access was granted

#### Scenario: Grant denied or read-back timeout
- **WHEN** a required grant is denied or its verification exceeds the deadline
- **THEN** Tsuyu reports unverified persistence with a repair/retry action while retaining an accurate live-service state

#### Scenario: Grants after reboot
- **WHEN** home opens after a reboot
- **THEN** readiness reflects current system access and actual startup result rather than a cached successful grant

#### Scenario: Only one auto-start mode allows
- **WHEN** uid mode is allow but package mode remains ignore, or the reverse
- **THEN** persistence is not reported ready and repair verifies both modes before reporting completion

### Requirement: Optional global key-expiry disabling
Tsuyu SHALL offer an explicit optional action to disable global ADB key expiry and explain its effect on all authorized keys beforehand. It SHALL preserve the current policy without explicit choice, verify a requested change and report failure without blocking normal enablement. Viewing or rebooting SHALL NOT apply this setting change.

#### Scenario: Explicit opt-in succeeds
- **WHEN** the user chooses expiry disabling after its global-effect explanation
- **THEN** Tsuyu sets `adb_allowed_connection_time` to zero through authenticated shell access and shows success only after read-back verification

#### Scenario: Optional action declined
- **WHEN** the user keeps the current policy, skips the option or presses Back before activating it
- **THEN** the policy remains untouched, Tsuyu can still be enabled and the long-offline renewed-confirmation limitation is explained when expiry remains enabled

#### Scenario: Setting or privilege unavailable
- **WHEN** the setting cannot be read/written or the shell server is unavailable
- **THEN** Tsuyu reports that the optional change is unavailable, offers recovery and does not claim expiry was disabled

#### Scenario: Optional operation times out
- **WHEN** the write or read-back exceeds its deadline
- **THEN** the outcome is unverified, Tsuyu reconciles actual state before retry and does not claim that a timed-out write definitely had no effect

#### Scenario: Optional setting after reboot
- **WHEN** the TV reboots or the user changes the expiry policy elsewhere
- **THEN** Tsuyu reports the current observed policy and does not restore a stored opt-in automatically

#### Scenario: Optional action navigation
- **WHEN** the explanation opens or returns from details
- **THEN** keeping the current policy holds initial focus, D-pad reaches the explicit disabling action without wrapping, Back preserves the setting and returns focus to the initiating control; if an action disappears, focus falls back under `tv-navigation`

### Requirement: Respect manual debugging disabling
Tsuyu SHALL respect USB debugging being disabled in system settings and SHALL NOT automatically re-enable it during startup, retry or reboot. It SHALL explain the unavailable automatic-start prerequisite and offer the existing setup step without modifying debugging on the user's behalf.

#### Scenario: User disables debugging
- **WHEN** USB debugging is disabled after Tsuyu enablement
- **THEN** a subsequent startup stops with setup-required status and offers settings recovery without changing debugging

#### Scenario: User restores debugging
- **WHEN** the user explicitly re-enables USB debugging in system settings and starts recovery
- **THEN** Tsuyu rechecks the prerequisite and follows `local-start` with the existing key

#### Scenario: Debugging state unavailable or timed out
- **WHEN** debugging state cannot be read or its check exceeds the deadline
- **THEN** Tsuyu reports unknown/unverified state with recovery rather than assuming permission to enable it

#### Scenario: Disabled debugging after reboot
- **WHEN** the TV reboots with USB debugging disabled
- **THEN** boot startup neither re-enables it nor claims success, and the next app opening explains the required manual setup step

### Requirement: Bounded automatic boot restart
After successful enablement, Tsuyu SHALL schedule an idempotent background restart when boot delivery is available and the manual stop policy permits it, reusing `local-start` and its private key. It SHALL wait only within a finite retry budget for required system services, avoid duplicate servers and never depend on wireless pairing, Internet connectivity or manual app launch for the normal supported boot path.

#### Scenario: Normal supported boot
- **WHEN** the TV reboots with USB debugging enabled, a still-authorized key and required boot access available, and no active manual stop
- **THEN** Tsuyu starts one shell server without opening its UI and P2 distributes the new binder; allowed clients observe granted access and shell uid after reattachment

#### Scenario: Delayed daemon
- **WHEN** boot delivery arrives before local debugging is ready and automatic restart is permitted
- **THEN** bounded background retries eventually start one server or store a recoverable startup failure

#### Scenario: User refuses renewed authorization
- **WHEN** the key requires renewed confirmation and the user refuses it
- **THEN** background startup grants nothing, records setup-required state and the next app opening exposes the key-confirmation recovery flow

#### Scenario: Boot support or endpoint unavailable
- **WHEN** automatic restart is permitted but boot delivery, system services or a supported local TCP endpoint is unavailable
- **THEN** the next app opening explains the missing prerequisite and offers repair/manual start without falsely claiming automatic restart

#### Scenario: Retry budget exhausted
- **WHEN** background startup exceeds its total deadline or finite attempts
- **THEN** it releases resources, stores an actionable failure and stops automatic retry until a subsequent relevant boot or user recovery

#### Scenario: Repeated boot and manual start requests
- **WHEN** repeated boot events or a manual start overlap and automatic restart is permitted
- **THEN** they use the same startup coordination and converge on one live shell server

### Requirement: Restart after manager update
When persistence is enabled and no manual stop is active, Tsuyu SHALL schedule restart on system MY_PACKAGE_REPLACED through the same startup coordinator. It SHALL resolve the current installed APK and preserve its key and matching client consent across same-signature updates. Uninstall SHALL leave no running server or scheduled resurrection.

#### Scenario: Update with persistence ready
- **WHEN** a same-signature update replaces Tsuyu with persistence ready and no active manual stop
- **THEN** P1 terminates the old server, replacement delivery schedules one new server from the new APK and clients regain binders with preserved matching consent

#### Scenario: Update refused or failed
- **WHEN** the user refuses an update or replacement does not complete
- **THEN** no replacement restart is triggered and the existing app/key/consent state remains

#### Scenario: Replacement delivery unavailable
- **WHEN** automatic restart is permitted but the device blocks replacement delivery or a prerequisite is removed
- **THEN** the next app opening reports unavailable restart and offers manual recovery without claiming success

#### Scenario: Replacement restart timeout
- **WHEN** restart after replacement exhausts the shared startup budget
- **THEN** Tsuyu records an actionable failure and avoids repeated or duplicate launches

#### Scenario: Updated installation after reboot
- **WHEN** the updated TV installation reboots with automatic restart permitted
- **THEN** boot startup uses the current APK and surviving key/consent rather than old process or classpath state

#### Scenario: Uninstall while running
- **WHEN** Tsuyu is uninstalled
- **THEN** P1 terminates the server and no update/boot worker recreates it

### Requirement: Persistence status and recovery navigation
Home SHALL show boot-preparation status, completed access effects and actionable startup errors using French resources. Its repair/details screens SHALL follow `tv-navigation`, preserve current service and client-access states and avoid changing settings merely by viewing status.

#### Scenario: Verified ready state
- **WHEN** live-service and persistence checks succeed
- **THEN** home displays both results in understandable French and details identify what Tsuyu changed

#### Scenario: Failed boot recovery
- **WHEN** a background failure is present and the user opens Tsuyu
- **THEN** its recovery action receives initial focus and retry/repair can proceed without a phone or computer

#### Scenario: User leaves repair
- **WHEN** the user presses Back in repair/details
- **THEN** home restores focus to its initiating action and no new persistence mutation occurs

#### Scenario: Missing access or status deadline
- **WHEN** access has been removed or a status lookup times out
- **THEN** readiness becomes unavailable/unverified with a visible recovery action rather than silently claiming success

#### Scenario: Focused recovery disappears
- **WHEN** a successful state update removes the focused retry/repair action
- **THEN** focus moves to the current main action with no edge wrapping

#### Scenario: Status after another reboot
- **WHEN** a later reboot succeeds or fails differently
- **THEN** current results replace the previous boot outcome while client authorization continues to follow `client-access`

### Requirement: Disable automatic startup
While automatic startup is enabled, the persistence screen SHALL offer « Désactiver le démarrage automatique ». Activating it SHALL stop future automatic boot and update restarts and the periodic authorization refresh, clear the stored authorization status and return the screen to its disclosure state. It SHALL NOT stop the running service, revoke client access or change debugging settings. The action SHALL follow `tv-navigation`.

#### Scenario: User disables automatic startup
- **WHEN** automatic startup is enabled and the user activates « Désactiver le démarrage automatique »
- **THEN** the screen shows the persistence disclosure with « Activer Tsuyu », the service state is unchanged and the action is no longer offered

#### Scenario: Reboot after disabling
- **WHEN** the TV reboots or Tsuyu is updated after automatic startup was disabled
- **THEN** no automatic restart or authorization refresh runs and home reports the service stopped with its start action

#### Scenario: User keeps automatic startup
- **WHEN** the user leaves the persistence screen with Back without activating the action
- **THEN** automatic startup stays enabled and home restores focus to its initiating action

#### Scenario: Storage unavailable or timeout
- **WHEN** the disabled state cannot be written within its deadline
- **THEN** the screen reports the persistence error with a retry, and automatic startup is not reported as disabled

#### Scenario: Focused action disappears
- **WHEN** disabling removes the focused action
- **THEN** focus moves to the current main action without edge wrapping

### Requirement: Renew debugging authorization while running
While automatic startup is enabled and the last authorization refresh reported a required authorization or a failure, the persistence screen SHALL offer « Renouveler l'autorisation » as its first, initially focused action. Activating it SHALL authenticate to adb with the app's key, show the authorization guidance while the system prompt waits and record that result, without restarting or stopping the server.

#### Scenario: User accepts the system prompt
- **WHEN** the user activates « Renouveler l'autorisation » and accepts « Toujours autoriser »
- **THEN** the warning disappears, the action is no longer offered and the running server was neither restarted nor stopped

#### Scenario: User refuses the system prompt
- **WHEN** the user refuses the system prompt or it is not answered within its deadline
- **THEN** the screen keeps the authorization-required message and the renewal action for another attempt

#### Scenario: Debugging unavailable
- **WHEN** adb is not reachable or the key cannot be loaded
- **THEN** the screen reports that the authorization could not be renewed and keeps the renewal action

#### Scenario: User cancels the wait
- **WHEN** the user activates « Annuler » while the system prompt waits
- **THEN** the renewal stops, the previous warning stays and focus returns to the renewal action

### Requirement: Authorization warning follows real authentication
The authorization warning SHALL clear only after an adb authentication with the app's key succeeds: a launch, the periodic refresh or a renewal. Manual recovery, repair or restart completion without authentication SHALL leave it unchanged.

#### Scenario: Repair while running
- **WHEN** the user activates « Réparer le démarrage » while the server is already running and the authorization warning is present
- **THEN** the warning remains until a renewal or a launch actually authenticates

#### Scenario: State after reboot
- **WHEN** the TV reboots before the authorization was renewed
- **THEN** the warning persists and a successful automatic restart that authenticates clears it

#### Scenario: Refresh fails again
- **WHEN** the periodic refresh fails after a renewal succeeded
- **THEN** the warning returns with the failure message and the renewal action

### Requirement: Damaged automatic-startup storage
When the automatic-startup file cannot be decoded, Tsuyu SHALL restart that file from empty and treat automatic startup as not configured. It SHALL NOT start the service automatically until the user enables automatic startup again. Authorizations, added catalogs, language and update settings SHALL be kept.

#### Scenario: Damaged file at boot
- **WHEN** the TV boots or Tsuyu is updated and the automatic-startup file is damaged
- **THEN** the service is not started automatically, even if automatic startup was on or a manual stop was saved

#### Scenario: User sets up again
- **WHEN** the user opens Tsuyu after the reset and completes the setup
- **THEN** automatic startup is saved and works at the next boot

### Requirement: Background work with a replaced key
When a background task finds a damaged key, Tsuyu SHALL replace it as defined in `local-start` and report that authorization is required if the new key is not accepted. Once a system prompt was refused or not answered, an automatic restart SHALL NOT open another one for the same boot or update event. The periodic authorization refresh SHALL open none. Later attempts SHALL reuse the new key.

#### Scenario: Nobody answers after a boot or an update
- **WHEN** an automatic restart replaces a damaged key and the system prompt is refused or not answered within its deadline
- **THEN** the restart ends as authorization required, is not retried for that event, and Home offers the recovery

#### Scenario: Refresh finds a damaged key
- **WHEN** the periodic refresh replaces a damaged key while adb is reachable
- **THEN** no system prompt opens, the running service is not stopped, and the authorization warning offers the renewal, which uses the same new key

### Requirement: Manual stop suspends automatic activity
A confirmed stop SHALL durably inhibit automatic startup and background ADB authorization refresh until a successful explicit start. Tsuyu SHALL preserve the configured auto-start setting, ADB key, system debugging settings and durable consent. Home and persistence status SHALL distinguish an intentional stop from a startup failure or a disabled preference.

#### Scenario: Stop persists across process death, reboot and update
- **WHEN** Tsuyu was stopped manually and its app process is recreated, the TV reboots or Tsuyu is replaced by a compatible update
- **THEN** queued or delivered events neither start the service nor refresh its ADB key, no automatic failure or success is reported for the intentional pause, and clients cannot get a new live binder until the user starts the service

#### Scenario: User starts successfully
- **WHEN** the user explicitly starts and Tsuyu verifies the live shell server
- **THEN** the pause is cleared and normal automatic startup and background refresh resume only if configured; an old event skipped because of the pause is not replayed as a new launch

#### Scenario: User cancels or fails to resume
- **WHEN** the user cancels startup, refuses ADB authorization, or start cannot finish because a prerequisite fails or times out
- **THEN** the intentional pause remains and Home shows the applicable recovery with a manual start path; no background retry takes over

#### Scenario: Stop policy cannot be saved
- **WHEN** saving the intentional pause fails or times out before shutdown is requested
- **THEN** Tsuyu does not request shutdown, reports the reason with retry, and reconciles the stored pause before claiming any change; an unreadable policy never permits an automatic launch or refresh

#### Scenario: Explicit settings change during pause
- **WHEN** the user changes automatic startup settings while the manual stop is active
- **THEN** that preference cannot implicitly lift the pause; if a flow needs a running service it routes the user to the explicit start action
