## MODIFIED Requirements

### Requirement: Consented persistence preparation
Tsuyu SHALL explain persistence mutations before applying them and display verified outcomes afterwards. Preparation SHALL be offered after the first verified shell start, as the optional « Relancer Tsuyu à chaque démarrage de la TV » step, and later from « Paramètres » › « Au démarrage ». Only « Activer » SHALL grant supported vendor AUTO_START in both uid and package modes through manager-authenticated operations, reading both back. Readiness SHALL require both modes allow when supported.

#### Scenario: First setup succeeds
- **WHEN** the first-launch assistant has verified the running server and the user activates « Activer » on the optional step, and the shell server grants and verifies required auto-start access
- **THEN** the assistant shows « Tout est prêt », and Home and « Au démarrage » separately report the running state and verified boot preparation

#### Scenario: User declines setup
- **WHEN** the user chooses « Plus tard » or leaves the optional step or the « Au démarrage » explanation with Back
- **THEN** Tsuyu applies no persistence mutation, does not claim reboot readiness, keeps the running service and shows « Désactivé » on the « Au démarrage » tile

#### Scenario: Vendor operation missing
- **WHEN** the platform does not recognize the vendor auto-start operation
- **THEN** Tsuyu distinguishes an absent vendor gate from an operation failure, continues standard boot scheduling and does not claim vendor access was granted

#### Scenario: Grant denied or read-back timeout
- **WHEN** a required grant is denied or its verification exceeds the deadline
- **THEN** Tsuyu reports unverified persistence with a repair/retry action while retaining an accurate live-service state

#### Scenario: Grants after reboot
- **WHEN** Home opens after a reboot
- **THEN** readiness reflects current system access and actual startup result rather than a cached successful grant

#### Scenario: Only one auto-start mode allows
- **WHEN** uid mode is allow but package mode remains ignore, or the reverse
- **THEN** persistence is not reported ready and repair verifies both modes before reporting completion

#### Scenario: Optional step navigation
- **WHEN** the optional step opens
- **THEN** « Activer » holds initial focus, left/right moves to « Plus tard » without wrapping, the rail is dimmed, and Back opens Home in its running state without any mutation

### Requirement: Persistence status and recovery navigation
Home's hero and « Au démarrage » tile SHALL show boot-preparation status and actionable startup errors; « Paramètres » › « Au démarrage » SHALL show completed access effects, repair and the optional expiry setting, in localized resources. These screens SHALL follow `tv-navigation`, preserve current service and client-access states and avoid changing settings merely by viewing status.

#### Scenario: Verified ready state
- **WHEN** live-service and persistence checks succeed
- **THEN** the « Au démarrage » tile shows « Activé » and the « Au démarrage » screen states in plain words that Tsuyu will restart with the TV; « Détails » identifies what Tsuyu changed

#### Scenario: Failed boot recovery
- **WHEN** a background failure is present and the user opens Tsuyu
- **THEN** the home hero states the failure with « Réparer » holding initial focus; it opens « Au démarrage », where « Réparer le démarrage » or « Renouveler l'autorisation » proceeds without a phone or computer

#### Scenario: User leaves repair
- **WHEN** the user presses Back in « Au démarrage », its expiry screen or « Détails »
- **THEN** the opener appears with focus on the initiating tile, hero action or entry, and no new persistence mutation occurs

#### Scenario: Focus in « Au démarrage »
- **WHEN** « Au démarrage » opens
- **THEN** « Renouveler l'autorisation » holds focus when "Renew debugging authorization while running" offers it, « Réparer le démarrage » holds it when automatic startup is unverified or failed, « Activer » holds it while restart at boot is off, and otherwise the « Autorisation permanente » entry does; « Désactiver » never holds it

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
While automatic startup is enabled, « Au démarrage » SHALL offer « Désactiver ». Activating it SHALL stop future automatic boot and update restarts and the periodic authorization refresh, clear the stored authorization status and return the screen to its explanation with « Activer ». It SHALL NOT stop the running service, revoke client access or change debugging settings. The action SHALL follow `tv-navigation` and never hold initial focus.

#### Scenario: User disables automatic startup
- **WHEN** automatic startup is enabled and the user moves to and activates « Désactiver »
- **THEN** the screen shows the explanation with « Activer » focused, the service state is unchanged, the tile shows « Désactivé » and the action is no longer offered

#### Scenario: Reboot after disabling
- **WHEN** the TV reboots or Tsuyu is updated after automatic startup was disabled
- **THEN** no automatic restart or authorization refresh runs and Home reports the service stopped with « Démarrer »

#### Scenario: User keeps automatic startup
- **WHEN** the user leaves « Au démarrage » with Back without activating the action
- **THEN** automatic startup stays enabled and the opener appears with its « Au démarrage » tile focused

#### Scenario: Storage unavailable or timeout
- **WHEN** the disabled state cannot be written within its deadline
- **THEN** the screen reports the persistence error with a retry, and automatic startup is not reported as disabled

#### Scenario: Focused action disappears
- **WHEN** disabling removes the focused action
- **THEN** focus moves to the current main action without edge wrapping
