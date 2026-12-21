# client-access Specification

## Purpose
Ensure client applications receive shell access only after explicit TV-user consent, with understandable requests and effective revocation.

## Requirements

### Requirement: Authenticated server-managed consent
Tsuyu SHALL manage access independently of Android permission grants, authenticate requesting uid/pid/package and bind confirmations to live pending requests. It SHALL persist decisions without allowing uid reuse or package replacement by an unrelated signer to inherit consent. All privileged operations SHALL check current authorization. Only an explicit user answer SHALL be recorded as a decision.

#### Scenario: User grants access
- **WHEN** an attached client calls `Shizuku.requestPermission(requestCode)` and the user authorizes its verified pending request
- **THEN** its upstream result listener receives the same requestCode with PERMISSION_GRANTED and `checkSelfPermission()` observes granted access

#### Scenario: User refuses
- **WHEN** the user chooses “Refuser” or dismisses an undecided request with Back
- **THEN** the matching listener receives PERMISSION_DENIED, no privilege is granted and rationale follows the server's recorded refusal state

#### Scenario: Missing requesting app or screen
- **WHEN** a request's client dies, its package disappears or the confirmation screen cannot be opened
- **THEN** the request expires without granting access or recording a refusal; a surviving client receives denial and Tsuyu offers recovery for the screen failure

#### Scenario: Pending-request deadline
- **WHEN** a request remains unanswered past its bounded deadline
- **THEN** it expires with denial without recording a refusal, a late confirmation cannot authorize it or another request, and the client's next request opens the confirmation again

#### Scenario: Decisions after reboot
- **WHEN** the TV reboots and the server restarts
- **THEN** persisted consent remains for matching installed identities, pending requests do not survive and a new unrelated installation inherits no access

#### Scenario: Manager update preserves decisions
- **WHEN** Tsuyu is updated with the same signing key and its shell server restarts
- **THEN** persisted matching client decisions survive and `checkSelfPermission()` after new-binder attachment reflects the preserved grant or denial

### Requirement: Remote permission confirmation
The request screen SHALL open over the requesting app, identify it with verified name/icon and explain the effect of access in French. It SHALL show “Autoriser” and “Refuser”, initially focus “Refuser” and follow `tv-navigation`. Completing or leaving the request SHALL return to the requesting app without granting on dismissal.

#### Scenario: Request screen navigation
- **WHEN** a live request opens
- **THEN** refusal holds focus, left/right reaches the visible opposite action without wrapping, up/down cannot escape the screen and center activates only the focused action

#### Scenario: Back and caller return
- **WHEN** the user presses Back or completes confirmation
- **THEN** the requesting app reappears; Back refuses the pending request rather than approving it

#### Scenario: Request disappears under focus
- **WHEN** the requesting process dies or the request expires while its action is focused
- **THEN** confirmation actions become invalid and the screen closes or shows a non-authorizing recovery action with valid focus

### Requirement: Authorized apps and effective revocation
Tsuyu SHALL list in « Accès des applications » each installed group with an authorized, refused or pending-cleanup decision: name/icon, a textual status and one action (« Retirer l'accès », « Autoriser une nouvelle demande » or the revoke retry), with empty, loading and error states. Revocation SHALL immediately deny privileged calls, terminate owned processes/UserServices and remove persisted consent. This screen SHALL follow `tv-navigation`.

#### Scenario: Successful revoke
- **WHEN** the user revokes an authorized app
- **THEN** it leaves the list, its later `checkSelfPermission()` observes denial after any required reattachment, its privileged calls fail and its owned processes/services cease

#### Scenario: Refused group is listed
- **WHEN** an installed client whose request was refused is present
- **THEN** its group appears with status « Accès refusé » and the action « Autoriser une nouvelle demande », after the authorized groups

#### Scenario: User leaves without revoking
- **WHEN** the user presses Back before activating an action
- **THEN** existing decisions remain and home restores focus to the « Accès des applications » entry

#### Scenario: Missing app or server
- **WHEN** the app is uninstalled or the server is unavailable
- **THEN** stale entries are reconciled or an actionable unavailable state appears; Tsuyu does not falsely report a completed live revoke or reset

#### Scenario: Revocation timeout
- **WHEN** revocation cannot complete within its deadline
- **THEN** Tsuyu distinguishes persisted denial from unfinished process cleanup and offers retry rather than displaying full success

#### Scenario: Navigation and disappearing row
- **WHEN** the list opens, the user navigates at its edges or a focused revoked, reset or uninstalled row disappears
- **THEN** focus begins on the first row action or empty-state return action, does not wrap and moves to the next row, previous row or return action in that order

#### Scenario: Revocation survives reboot
- **WHEN** a revoked client reconnects after reboot
- **THEN** it has no inherited grant and must request access again through the live server

### Requirement: Explicit shared-UID consent
Tsuyu SHALL treat installed applications sharing an Android user/UID as one access group. Permission requests and authorized-app views SHALL identify all related applications and explain that granting or revoking affects the group. Persisted consent SHALL be invalidated when the verified group identity changes.

#### Scenario: Group authorization
- **WHEN** a client sharing its uid calls `Shizuku.requestPermission` and the user grants after seeing the related applications
- **THEN** attached group members observe granted access through `checkSelfPermission()` and the requesting client receives its matching granted callback

#### Scenario: Group refusal and revocation
- **WHEN** the user refuses the group request or revokes a displayed group
- **THEN** no group member receives access from that request, or every member's existing grant and owned privileged children are revoked respectively

#### Scenario: Identity resolution unavailable
- **WHEN** related package identities cannot be resolved
- **THEN** Tsuyu does not offer an incomplete group authorization and reports an actionable identity error

#### Scenario: Group lookup timeout
- **WHEN** group identity lookup exceeds its deadline
- **THEN** confirmation cannot grant access using an unchecked member set and exposes retry or refusal

#### Scenario: Membership change after reboot
- **WHEN** reboot or package reconciliation reveals a changed member/signing identity set
- **THEN** previous group consent is invalidated and clients observe denial until the changed group is explicitly authorized

#### Scenario: Group view navigation
- **WHEN** a shared-UID group appears in a request or authorized-app screen
- **THEN** related names are visible without a hidden gesture, actions retain the screen's initial focus and edge/Back/restoration behavior from `tv-navigation`

### Requirement: Refusal reset to undecided
Activating « Autoriser une nouvelle demande » SHALL clear the recorded refusal of that identity group through a manager-only server operation with a bounded deadline. It SHALL NOT grant access, terminate processes or reuse revocation wording. The client's next `Shizuku.requestPermission` SHALL open the normal confirmation with « Refuser » initially focused.

#### Scenario: Reset then new request
- **WHEN** the user resets a refused group and the client later calls `Shizuku.requestPermission(requestCode)` after reattachment
- **THEN** `checkSelfPermission()` stays denied until the decision, `shouldShowRequestPermissionRationale()` returns false, the confirmation opens with « Refuser » focused and the listener receives the matching result

#### Scenario: Refused again
- **WHEN** the user refuses the new request
- **THEN** the listener receives PERMISSION_DENIED, the group returns to the list as refused and rationale reports the recorded refusal again

#### Scenario: Client or identity missing
- **WHEN** the client is uninstalled or its identity no longer matches the recorded group before the reset completes
- **THEN** the row is removed, no decision is written for another identity and the list shows the current state

#### Scenario: Reset storage failure or timeout
- **WHEN** the server cannot persist the reset or the deadline expires
- **THEN** the row keeps status « Accès refusé », an error names the cause and the action remains focused for retry; no partial grant exists

#### Scenario: Reset after reboot
- **WHEN** the TV reboots after a successful reset
- **THEN** the group stays undecided, no request survives and the client must call `requestPermission` again

### Requirement: Recorded refusal answers without a prompt
A recorded refusal SHALL answer later permission requests of the same identity group with denial and SHALL NOT open the confirmation screen until the user resets it in « Accès des applications ».

#### Scenario: Refused client requests again
- **WHEN** a client whose identity group has a recorded refusal calls `Shizuku.requestPermission(requestCode)` again
- **THEN** its listener receives PERMISSION_DENIED for that requestCode, `shouldShowRequestPermissionRationale()` returns true and no confirmation screen opens

#### Scenario: Refusal reset
- **WHEN** the user resets the refused group and the client requests permission again
- **THEN** the confirmation screen opens following "Refusal reset to undecided"

#### Scenario: Refusal after reboot
- **WHEN** the TV reboots and a client with a persisted refusal requests permission
- **THEN** it receives PERMISSION_DENIED without a confirmation screen
