## MODIFIED Requirements

### Requirement: Authenticated server-managed consent
Tsuyu SHALL manage access independently of Android permission grants, authenticate requesting uid/pid/package and bind confirmations to live pending requests. Only explicit permanent grants and refusals SHALL be persisted. Neither uid reuse nor package replacement by an unrelated signer SHALL inherit consent. All privileged operations SHALL check current authorization.

#### Scenario: User grants access
- **WHEN** an attached client calls `Shizuku.requestPermission(requestCode)` and the user authorizes its verified pending request
- **THEN** its upstream result listener receives the same requestCode with PERMISSION_GRANTED and `checkSelfPermission()` observes granted access

#### Scenario: User refuses
- **WHEN** the user chooses « Refuser » or dismisses an undecided request with Back
- **THEN** the matching listener receives PERMISSION_DENIED, no privilege is granted and rationale follows the server's recorded refusal state

#### Scenario: Missing requesting app or screen
- **WHEN** a request's client dies, its package disappears or the confirmation screen cannot be opened
- **THEN** the request expires without granting access or recording a refusal; a surviving client receives denial and Tsuyu offers recovery for the screen failure

#### Scenario: Pending-request deadline
- **WHEN** a request remains unanswered past its bounded deadline
- **THEN** it expires with denial without recording a refusal, a late confirmation cannot authorize it or another request, and the client's next request opens the confirmation again

#### Scenario: Same request repeated while pending
- **WHEN** the user leaves the confirmation screen with the TV's Home key and the same client process calls `Shizuku.requestPermission(requestCode)` again with the same code before the deadline
- **THEN** the pending request is shown again with its original deadline, the call does not throw, and the client receives a single result

#### Scenario: Decisions after reboot
- **WHEN** the TV reboots and the server restarts
- **THEN** persisted consent remains for matching installed identities, temporary grants and pending requests do not survive, and a new unrelated installation inherits no access

#### Scenario: Manager update preserves decisions
- **WHEN** Tsuyu is updated with the same signing key and its shell server restarts
- **THEN** persisted matching client decisions survive and `checkSelfPermission()` after new-binder attachment reflects only the preserved grant or denial

### Requirement: Remote permission confirmation
The request screen SHALL open over the requesting app, identify it with verified name/icon, explain the effect of access and follow `tv-navigation`. It SHALL offer four equal choices in one step: « Toujours autoriser », initially focused, « Jusqu'à la fermeture de l'application », « Jusqu'à l'arrêt de Tsuyu » and « Refuser ». No access SHALL be granted until a granting choice is activated on the visible screen. Back SHALL refuse. Completing the request SHALL return to the requesting app.

#### Scenario: Request screen navigation
- **WHEN** a live request opens and the user moves between the choices
- **THEN** « Toujours autoriser » holds focus first, directions follow the visible grid without wrapping, focus cannot leave the four choices or reach the dimmed rail, and center activates only the focused choice

#### Scenario: Each choice
- **WHEN** the user activates « Toujours autoriser », « Jusqu'à la fermeture de l'application », « Jusqu'à l'arrêt de Tsuyu » or « Refuser »
- **THEN** Tsuyu records a permanent grant, a grant until the last connection ends, a grant until the service instance ends, or a durable refusal respectively, under "Two temporary grant lifetimes", and the listener receives the matching result

#### Scenario: Key pressed before the screen appeared
- **WHEN** the center key went down before the request screen was shown and is released while « Toujours autoriser » has focus
- **THEN** nothing is granted or refused; only a press whose key-down happens while the choices are shown can activate one

#### Scenario: Rapid presses while the screen appears
- **WHEN** the user keeps pressing the center key as the request screen appears
- **THEN** no choice is activated until the presses pause for the reading delay

#### Scenario: Back and caller return
- **WHEN** the user presses Back or completes a choice
- **THEN** the requesting app reappears; Back refuses the pending request rather than approving it, and there is no intermediate duration screen

#### Scenario: Request disappears under focus
- **WHEN** the requesting process dies or the request expires while a choice is focused
- **THEN** the choices become invalid and the screen closes or shows a non-authorizing explanation with « Fermer » focused

#### Scenario: Request after reboot
- **WHEN** the TV reboots while the request screen is open
- **THEN** no choice made on a pre-reboot screen can grant access, and the client must call `Shizuku.requestPermission` again

### Requirement: Authorized apps and effective revocation
« Applications » SHALL show one row per access group (the apps sharing one Android UID), under chips « Autorisées », « Refusées » and « Autres » with counts. « Autres » SHALL list detected apps that never asked, as `client-connection-diagnostics` defines. Each row SHALL show identities and a textual status and open the group's detail page, which offers the applicable revoke, reset or cleanup retry. Revocation SHALL deny calls at once, end owned processes/UserServices and clear consent.

#### Scenario: Successful revoke
- **WHEN** the user moves to and activates « Retirer l'accès » in an authorized group's detail page, including a temporary grant
- **THEN** the detail page closes to the list, the group leaves it, its later `checkSelfPermission()` observes denial after any required reattachment, its privileged calls fail and its owned processes/services cease

#### Scenario: Refused group is listed
- **WHEN** an installed client whose request was refused is present
- **THEN** its group appears under « Refusées » with status « Accès refusé », in the sun role in the row and on its page, and its detail page focuses « Permettre une nouvelle demande », with the note that the app must ask again

#### Scenario: Detail page actions and focus
- **WHEN** the detail page of an authorized group opens
- **THEN** it shows every member, the access status, the « Connexion » card of `client-connection-diagnostics`, « Actualiser l'état » with initial focus and « Retirer l'accès » with the note that removal also stops the app; « Retirer l'accès » never holds initial or fallback focus; a group under « Autres » shows only the « Connexion » card and « Actualiser l'état »

#### Scenario: Row notices
- **WHEN** binder delivery to a group failed, or its temporary grant ended because its connection could not be verified
- **THEN** its row shows « Accès non transmis » in the error role or « Accès temporaire terminé » in the sun role, on that line only, and its detail page shows the same state in the same colour and explains what to do

#### Scenario: User leaves without revoking
- **WHEN** the user presses Back in a detail page or the list before activating an action
- **THEN** existing decisions remain; the detail page returns to its opener, the list row or the Home card, with that control focused, and Back from the list returns Home to the « Applications autorisées » block

#### Scenario: Missing app or server
- **WHEN** the app is uninstalled or the server is unavailable
- **THEN** stale entries are reconciled or an actionable state appears, such as « Tsuyu est arrêté » with « Démarrer Tsuyu » that opens Home with its start action focused; Tsuyu does not falsely report a completed live revoke or reset

#### Scenario: Revocation timeout
- **WHEN** revocation cannot complete within its deadline
- **THEN** Tsuyu distinguishes effective denial from unfinished process cleanup, keeps the row with status « Retrait incomplet », and its detail page focuses « Terminer le retrait » with only the unfinished line in the error role

#### Scenario: Navigation and disappearing row
- **WHEN** the list opens, the user navigates at its edges or between chips, or a focused revoked, expired, reset or uninstalled row disappears
- **THEN** focus begins on the first row of « Autorisées », otherwise the first non-empty chip's first row, otherwise the content without a control as `tv-navigation` states; up from the first row reaches the chips, where left/right moves between them and center shows that chip; nothing wraps; a removed row moves focus to the next row, previous row, active chip in that order

#### Scenario: Revocation survives reboot
- **WHEN** a revoked client reconnects after reboot
- **THEN** it has no inherited grant and must request access again through the live server

### Requirement: Refusal reset to undecided
Activating « Permettre une nouvelle demande » in a refused group's detail page SHALL clear the recorded refusal of that identity group through a manager-only server operation with a bounded deadline. It SHALL NOT grant access, terminate processes or reuse revocation wording. The client's next `Shizuku.requestPermission` SHALL open the normal confirmation with « Toujours autoriser » initially focused.

#### Scenario: Reset then new request
- **WHEN** the user resets a refused group and the client later calls `Shizuku.requestPermission(requestCode)` after reattachment
- **THEN** `checkSelfPermission()` stays denied until the decision, `shouldShowRequestPermissionRationale()` returns false, the confirmation opens with « Toujours autoriser » focused and the listener receives the matching result

#### Scenario: Refused again
- **WHEN** the user refuses the new request
- **THEN** the listener receives PERMISSION_DENIED, the group returns to « Refusées » and rationale reports the recorded refusal again

#### Scenario: Client or identity missing
- **WHEN** the client is uninstalled or its identity no longer matches the recorded group before the reset completes
- **THEN** the row is removed, no decision is written for another identity and the list shows the current state

#### Scenario: Reset storage failure or timeout
- **WHEN** the server cannot persist the reset or the deadline expires
- **THEN** the group keeps status « Accès refusé », an error names the cause and « Permettre une nouvelle demande » remains focused for retry; no partial grant exists

#### Scenario: Reset after reboot
- **WHEN** the TV reboots after a successful reset
- **THEN** the group stays undecided, no request survives and the client must call `requestPermission` again

### Requirement: Recorded refusal answers without a prompt
A recorded refusal SHALL answer later permission requests of the same identity group with denial and SHALL NOT open the confirmation screen until the user resets it in « Applications ».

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
- **WHEN** the user selects « Jusqu'à la fermeture de l'application » for a verified pending request
- **THEN** the matching listener receives PERMISSION_GRANTED, connected group clients can use privileged calls, and access remains only while at least one authenticated client connection of that group is live; returning to the launcher alone does not establish a disconnect

#### Scenario: Last client disconnects
- **WHEN** the last authenticated group client connection detaches or its attaching process or callback dies
- **THEN** the connection grant is no longer effective, its remaining owned privileged processes and UserServices are cleaned up under `shizuku-api`, and a later client observes denial with no recorded refusal and can request again; pending cleanup never restores access

#### Scenario: Callback outlives the attaching process
- **WHEN** the last verified attaching process dies while its callback still appears live, or a new process reuses its PID
- **THEN** neither the callback nor the replacement process can keep the connection grant effective; the replacement receives denial after attachment and must request again

#### Scenario: Grant until Tsuyu stops
- **WHEN** the group reconnects after all its app processes stop but the same Tsuyu service instance is still live
- **THEN** a grant made with « Jusqu'à l'arrêt de Tsuyu » remains listed and `checkSelfPermission()` observes granted after reattachment

#### Scenario: Service restarts or the TV reboots
- **WHEN** Tsuyu stops, dies, is replaced, or the TV reboots and clients later obtain a new binder
- **THEN** neither temporary duration survives, `checkSelfPermission()` observes denial for a previously temporary-only group and its next `requestPermission` opens a new request

#### Scenario: Refusal and permanent access
- **WHEN** the user chooses « Refuser » or « Toujours autoriser »
- **THEN** existing durable refusal or grant semantics apply and a later connection or server restart does not change the recorded decision

#### Scenario: Identity or liveness unavailable
- **WHEN** the package identity changes, the group can no longer be verified, or the request expires or loses its live owner before confirmation
- **THEN** no grant is issued to the unchecked identity, later privileged calls are denied until valid consent, and a late confirmation cannot change another request

#### Scenario: Process lifetime cannot be verified
- **WHEN** the current attaching process lifetime cannot be observed within its deadline when granting or enforcing a connection-limited authorization
- **THEN** Tsuyu does not grant or retain connection-limited access based on callback liveness alone; it reports the unavailable duration or loss of verification without falling back to a longer grant

#### Scenario: Temporary grant status
- **WHEN** the user checks « Applications » or the home « Applications autorisées » block during a temporary grant
- **THEN** the grant shows « Jusqu'à la fermeture » or « Jusqu'à l'arrêt de Tsuyu », distinct from « Toujours autorisée », and can be revoked with « Retirer l'accès »; access ending is not displayed as recorded refusal
