## MODIFIED Requirements

### Requirement: Installation through the service
In standalone builds, Tsuyu SHALL install a verified update through a manager-only server operation that opens a PackageInstaller session as shell for package `fr.sygix.tsuyu` only, recomputes SHA-256 while copying and commits without user dialog. The operation SHALL be unreachable through the Shizuku client binder and SHALL accept no package name or path. It SHALL require a running service, ready `boot-persistence` and no manual stop, all checked again before commit.

#### Scenario: Manual update
- **WHEN** the user activates « Mettre à jour vers X » with the service running, persistence ready and no active manual stop
- **THEN** progress is shown, the package is replaced without any dialog and the restart follows « Restart after a Tsuyu update »

#### Scenario: Preparation required
- **WHEN** persistence is not ready when the user activates « Mettre à jour vers X »
- **THEN** the existing P3 disclosure and preparation run first; a verified ready outcome continues the update only if no manual stop is active, and a refusal or failed preparation installs nothing and returns focus to « Mettre à jour vers X »

#### Scenario: Service stopped
- **WHEN** the service is not running or a manual stop is active
- **THEN** update installation actions are unavailable and « Démarrez Tsuyu pour installer la mise à jour. » is shown; checking stays available

#### Scenario: Installer refuses or session fails
- **WHEN** the copied digest differs, Android rejects the package (signature, downgrade, storage) or the device requires a confirmation
- **THEN** the session is abandoned, the running server and key are untouched and the installer cause is shown

#### Scenario: Installation timeout
- **WHEN** the session does not report a result within its deadline
- **THEN** the session is abandoned when still open, « Délai dépassé » is shown and the installed version is re-read before any retry

#### Scenario: Unauthorized caller
- **WHEN** a Shizuku client or any caller other than the authenticated manager attempts installation
- **THEN** no session is opened and the client's API calls behave as before

#### Scenario: Manual stop before installer commit
- **WHEN** the manual stop is durably recorded before PackageInstaller commits a prepared session
- **THEN** the update is not committed; Tsuyu abandons the still-open session and shows the manual stop status rather than claiming that an update installed

### Requirement: Restart after a Tsuyu update
In standalone builds, after an update installed by Tsuyu replaces the package, the old server SHALL exit under `local-start`. A new server SHALL start from the new APK without user interaction only when the `boot-persistence` policy permits it. Matching consent SHALL be preserved. A skipped restart due to manual stop SHALL NOT be shown as a failed restart; actual failures SHALL be shown on Home like failed boot restarts, with recovery focused.

#### Scenario: Update then automatic restart
- **WHEN** a Tsuyu-installed update succeeds and `boot-persistence` permits automatic restart
- **THEN** a client observes `binderDied`, then a new binder through `Shizuku.addBinderReceivedListenerSticky`, and `checkSelfPermission()` reflects its preserved decision

#### Scenario: First home after update
- **WHEN** the user opens Tsuyu after the update
- **THEN** Home shows « Mis à jour vers X » once, then the current service status, including manual stop if active

#### Scenario: Replacement delivery blocked
- **WHEN** automatic restart is permitted but the device does not deliver package replacement or debugging is off
- **THEN** the P3 outcome for that cause is stored and Home offers its recovery; the service is not reported as running

#### Scenario: Restart timeout or key prompt
- **WHEN** an attempted restart exhausts the shared startup budget or the key requires « Autoriser le débogage »
- **THEN** the P3 timeout or authentication outcome is shown with its recovery action

#### Scenario: Reboot after update
- **WHEN** the TV reboots after the update
- **THEN** automatic restart uses the new APK and preserved key only if permitted; an active manual stop still requires explicit startup

#### Scenario: Installer committed before manual stop
- **WHEN** PackageInstaller has committed a Tsuyu update, the user confirms stop and its policy is saved before replacement completes
- **THEN** replacement may finish and the old binder dies, but no new binder is delivered until the user starts Tsuyu explicitly; after that start the client receives a binder from the new APK and `checkSelfPermission()` reflects its preserved matching decision

### Requirement: Silent automatic update
In standalone builds, « Mises à jour automatiques » SHALL be disabled by default and persisted. Enabling it SHALL require `boot-persistence` ready, with existing preparation first if needed. Only while the saved setting is enabled SHALL Tsuyu automatically download, verify and install an eligible update, subject to the idle and installation requirements. Fresh opt-in after replacement SHALL follow `release-distribution`.

#### Scenario: Silent update when idle
- **WHEN** auto-update is on, a newer eligible release exists and the server is idle and eligible for installation
- **THEN** the update is installed without any screen or dialog, restart follows « Restart after a Tsuyu update », and the update screen later shows « Mis à jour vers X »

#### Scenario: Automatic updates are off
- **WHEN** the saved auto-update setting is off, including after the user turns it off, and a newer eligible release exists while the service is otherwise ready and idle
- **THEN** Tsuyu neither downloads nor installs the update silently; explicit update actions remain subject to their own prerequisites

#### Scenario: Enabling refused
- **WHEN** the user enables the setting but refuses or fails persistence preparation
- **THEN** the setting stays off and nothing is installed

#### Scenario: Prerequisite lost
- **WHEN** the service is stopped, debugging is off, preparation is no longer ready at install time or a manual stop blocks installer commit
- **THEN** nothing is installed, the cause is stored and shown on Home and on the update screen

#### Scenario: State after reboot
- **WHEN** the TV reboots with auto-update on and a verified file pending
- **THEN** the file is deleted at cold start and the next automatic check downloads it again

### Requirement: Idle gate for silent installation
In standalone builds, a silent installation SHALL wait until a manager-only server query reports idle: no client-owned remote process, no live UserService, no pending permission request and Tsuyu not in the foreground. While busy, the verified file SHALL be kept and idle re-evaluated at most every 15 minutes for up to 24 hours, then dropped. Idleness SHALL NOT override other installation prerequisites.

#### Scenario: Idle server
- **WHEN** the query reports idle and other installation prerequisites hold
- **THEN** installation proceeds immediately

#### Scenario: Client busy
- **WHEN** a client holds a remote process or UserService or a permission request is pending
- **THEN** installation waits and does not interrupt it; after 24 hours without idle the file is dropped and the next daily check starts over

#### Scenario: Binder-only clients
- **WHEN** clients only hold the binder without processes or UserServices
- **THEN** those clients do not prevent an idle result; once an eligible update replaces the package they observe `binderDied` and receive a new binder when the service restarts under « Restart after a Tsuyu update »

#### Scenario: Idle query unavailable or timeout
- **WHEN** the service is unreachable or the idle query exceeds its deadline
- **THEN** the server is treated as busy and re-evaluated later

#### Scenario: Reboot while waiting
- **WHEN** the TV reboots while installation waits
- **THEN** the pending file is deleted at cold start and the next automatic check starts over
