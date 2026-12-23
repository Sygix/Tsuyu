## MODIFIED Requirements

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

## ADDED Requirements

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
