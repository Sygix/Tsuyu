# client-access Specification

## Purpose
Ensure client applications receive shell access only after explicit TV-user consent, with understandable requests and effective revocation.

## Requirements

### Requirement: Authenticated server-managed consent
Tsuyu SHALL manage access independently of Android permission grants, authenticate requesting uid/pid/package and bind confirmations to live pending requests. Only explicit permanent grants and refusals SHALL be persisted. Neither uid reuse nor package replacement by an unrelated signer SHALL inherit consent. All privileged operations SHALL check current authorization.

#### Scenario: User grants access
- **WHEN** an attached client calls `Shizuku.requestPermission(requestCode)` and the user authorizes its verified pending request
- **THEN** its upstream result listener receives the same requestCode with PERMISSION_GRANTED and `checkSelfPermission()` observes granted access

#### Scenario: User refuses
- **WHEN** the user chooses « Refuser » or dismisses an undecided request with Back from its first screen
- **THEN** the matching listener receives PERMISSION_DENIED, no privilege is granted and rationale follows the server's recorded refusal state

#### Scenario: Missing requesting app or screen
- **WHEN** a request's client dies, its package disappears or the confirmation screen cannot be opened
- **THEN** the request expires without granting access or recording a refusal; a surviving client receives denial and Tsuyu offers recovery for the screen failure

#### Scenario: Pending-request deadline
- **WHEN** a request remains unanswered past its bounded deadline
- **THEN** it expires with denial without recording a refusal, a late confirmation cannot authorize it or another request, and the client's next request opens the confirmation again

#### Scenario: Decisions after reboot
- **WHEN** the TV reboots and the server restarts
- **THEN** persisted consent remains for matching installed identities, temporary grants and pending requests do not survive, and a new unrelated installation inherits no access

#### Scenario: Manager update preserves decisions
- **WHEN** Tsuyu is updated with the same signing key and its shell server restarts
- **THEN** persisted matching client decisions survive and `checkSelfPermission()` after new-binder attachment reflects only the preserved grant or denial

### Requirement: Remote permission confirmation
The request screen SHALL open over the requesting app, identify it with verified name/icon, explain the effect of access and follow `tv-navigation`. It SHALL initially focus « Refuser » and offer « Choisir la durée »; no access SHALL be granted until an explicit duration is chosen. Completing or dismissing the request from its first screen SHALL return to the requesting app.

#### Scenario: Request screen navigation
- **WHEN** a live request opens and the user moves from refusal to the duration control
- **THEN** left/right follows the visible actions without wrapping, up/down cannot escape, and center on the duration control opens the duration screen without granting access

#### Scenario: Back and caller return
- **WHEN** the user presses Back from duration selection, then presses Back from the first request screen, or completes confirmation
- **THEN** the first Back returns focus to « Choisir la durée » without deciding, the second dismisses without recording consent, and dismissal or a completed decision returns to the requester

#### Scenario: Request disappears under focus
- **WHEN** the requesting process dies or the request expires while its action is focused
- **THEN** confirmation actions become invalid and the screen closes or shows a non-authorizing recovery action with valid focus

### Requirement: Authorized apps and effective revocation
Tsuyu SHALL list in « Accès des applications » each installed group with a permanent grant, temporary grant, refusal or pending cleanup, with name/icon, textual status and a single applicable revoke, reset or cleanup retry action. Revocation SHALL deny calls immediately, terminate owned processes/UserServices and clear consent. The list SHALL follow `tv-navigation`.

#### Scenario: Successful revoke
- **WHEN** the user revokes an authorized app, including a temporary grant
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
- **THEN** Tsuyu distinguishes effective denial from unfinished process cleanup and offers retry rather than displaying full success

#### Scenario: Navigation and disappearing row
- **WHEN** the list opens, the user navigates at its edges or a focused revoked, expired, reset or uninstalled row disappears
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

### Requirement: Two temporary grant lifetimes
Tsuyu SHALL offer a grant until the last authenticated client connection of the verified group ends, and a grant until the current Tsuyu service instance ends. A connection SHALL count only while its authenticated attaching process and callback are both live. Both grants SHALL remain in memory and use normal upstream consent, identity and revocation rules. Only explicit permanent authorization SHALL create a durable grant.

#### Scenario: Grant for this connection
- **WHEN** the user selects the connection-limited duration for a verified pending request
- **THEN** the matching listener receives PERMISSION_GRANTED, connected group clients can use privileged calls, and access remains only while at least one authenticated client connection of that group is live; returning to the launcher alone does not establish a disconnect

#### Scenario: Last client disconnects
- **WHEN** the last authenticated group client connection detaches or its attaching process or callback dies
- **THEN** the connection grant is no longer effective, its remaining owned privileged processes and UserServices are cleaned up under `shizuku-api`, and a later client observes denial with no recorded refusal and can request again; pending cleanup never restores access

#### Scenario: Callback outlives the attaching process
- **WHEN** the last verified attaching process dies while its callback still appears live, or a new process reuses its PID
- **THEN** neither the callback nor the replacement process can keep the connection grant effective; the replacement receives denial after attachment and must request again

#### Scenario: Grant until Tsuyu stops
- **WHEN** the group reconnects after all its app processes stop but the same Tsuyu service instance is still live
- **THEN** a grant until Tsuyu stops remains listed and `checkSelfPermission()` observes granted after reattachment

#### Scenario: Service restarts or the TV reboots
- **WHEN** Tsuyu stops, dies, is replaced, or the TV reboots and clients later obtain a new binder
- **THEN** neither temporary duration survives, `checkSelfPermission()` observes denial for a previously temporary-only group and its next `requestPermission` opens a new request

#### Scenario: Refusal and permanent access
- **WHEN** the user explicitly refuses instead of choosing a duration, or chooses permanent access
- **THEN** existing durable refusal or grant semantics apply and a later connection or server restart does not change the recorded decision

#### Scenario: Identity or liveness unavailable
- **WHEN** the package identity changes, the group can no longer be verified, or the request expires or loses its live owner before confirmation
- **THEN** no grant is issued to the unchecked identity, later privileged calls are denied until valid consent, and a late confirmation cannot change another request

#### Scenario: Process lifetime cannot be verified
- **WHEN** the current attaching process lifetime cannot be observed within its deadline when granting or enforcing a connection-limited authorization
- **THEN** Tsuyu does not grant or retain connection-limited access based on callback liveness alone; it reports the unavailable duration or loss of verification without falling back to a longer grant

#### Scenario: Temporary grant status
- **WHEN** the user checks « Accès des applications » during a temporary grant
- **THEN** the grant's actual duration is visible distinctly from permanent access and can be revoked using the normal action; access ending is not displayed as recorded refusal

### Requirement: Damaged authorization storage
When the authorization file cannot be decoded, Tsuyu SHALL restart that file from empty and the server SHALL start with no recorded decision. An empty file SHALL NOT grant access to any app. Automatic startup, added catalogs, language and update settings SHALL be kept.

#### Scenario: Server starts with a damaged file
- **WHEN** the server starts and the authorization file is damaged
- **THEN** it becomes ready, and for an app that was authorized before, `checkSelfPermission()` returns PERMISSION_DENIED and privileged calls are refused

#### Scenario: App asks again
- **WHEN** an app authorized or refused before the reset calls `Shizuku.requestPermission(requestCode)`
- **THEN** the confirmation screen opens, and access is granted only if the user authorizes it
