## MODIFIED Requirements

### Requirement: Remote focus contract
Every Tsuyu screen SHALL define initial focus on its main action. A destructive action that runs without confirmation SHALL never hold initial focus. D-pad moves SHALL follow visible spatial order without edge wrap-around. Back SHALL go from a detail to its section, from a section to Home, and exit only from Home. The Back key SHALL replace on-screen « Retour » actions. Return navigation SHALL restore the initiating control, or the current main action if it disappeared.

#### Scenario: Home and guided setup
- **WHEN** Home, a first-launch step, an error or a help page opens
- **THEN** focus is on the hero's contextual action (start, configure, resume, retry, repair or caller return) when Home shows one, otherwise on the first authorized-app card, otherwise on the « Découvrir plus d'applications » banner; a step, error or help page focuses its step action, fix action or first entry respectively

#### Scenario: Navigation at edges
- **WHEN** the user presses a direction at the first or last available control
- **THEN** focus stays within the visible controls without wrapping or escaping to off-screen content; Left at the content's left edge of a sub-screen enters the navigation rail as "Section navigation rail" defines

#### Scenario: Back and return from settings
- **WHEN** the user presses Back in a detail, a first-launch step or help, or returns from Android settings or another app
- **THEN** the previous screen appears with focus restored to its initiating control, or its main action when the control no longer exists

#### Scenario: Back from a section
- **WHEN** the user presses Back on the top screen of « Applications », « Découvrir », « Paramètres » or « Aide »
- **THEN** Home appears with focus on the block that maps to that section, and Tsuyu does not exit

#### Scenario: Return action replaced by the Back key
- **WHEN** a requirement of any capability names a « Retour » action or a return action on a screen of this redesign
- **THEN** the remote's Back key performs that return, and the hint bar names its destination; a screen shows no separate « Retour » button

#### Scenario: Destructive action never focused by default
- **WHEN** a screen offers an action that removes access, removes a source, disables a setting or deletes a delay without a confirmation step
- **THEN** that action never receives initial or fallback focus; it is focused only when the user moves to it

#### Scenario: Changed state removes focused control
- **WHEN** startup completion or another state transition removes the focused action
- **THEN** focus moves to the new main action or the first remaining visible control without requiring touch

#### Scenario: Nothing focusable in the content
- **WHEN** a sub-screen shows only a loading or empty state with no focusable control
- **THEN** focus rests on the active rail entry with the rail expanded; Back returns to Home, and when content controls appear focus moves to the screen's main action and the rail collapses

#### Scenario: Home exit
- **WHEN** the user presses Back on Home
- **THEN** Tsuyu exits to the previous application or TV launcher

### Requirement: Couch-readable localized presentation
Tsuyu SHALL use localized resource strings in its five supported languages (English, French, German, Spanish and Italian), a dark Material 3 Expressive TV interface built from the design-system roles, safe-area padding and body text of at least 16 sp. Primary text SHALL be short and non-technical. Focus SHALL be visible without resizing; state SHALL be expressed in text, not colour alone. Idle screens SHALL not animate or poll; transitions SHALL respect animation scale.

#### Scenario: Readable stable state
- **WHEN** a screen has no pending operation or state change
- **THEN** it presents a stable textual status in the selected language, visible focus and no repeating animation or refresh

#### Scenario: Error recovery
- **WHEN** an operation fails
- **THEN** the screen names a likely cause in the selected language and offers a visible recovery action usable with the remote

#### Scenario: Reduced motion
- **WHEN** system animations are disabled
- **THEN** state and focus remain legible without forced motion, and the rail expands and collapses without animation

#### Scenario: Material presentation across journeys
- **WHEN** the user moves between Home, first launch, consent, « Applications », « Découvrir », « Paramètres » and « Aide »
- **THEN** the same design-system colour roles, Figtree typography roles, Expressive shapes, radii and focus treatment apply throughout

#### Scenario: Plain wording
- **WHEN** a title, body text, status or action label is shown outside « Détails » or an explicitly labelled technical detail
- **THEN** it names effects in everyday words without protocol names, numeric identifiers or internal component names, and each string exists in all five languages

### Requirement: Shared visual roles and action states
Tsuyu SHALL present consistent resting, focused, unavailable and destructive action states. Only the focused element SHALL carry focus: a white outline outside its shape plus a soft shadow, without changing its size or colour. Error colour SHALL mark only the failing line, icon or badge, never a whole card or hero; text and icons on an error container SHALL be `#FFDAD6`. Appearance SHALL NOT imply success the owning capability has not verified.

#### Scenario: Focused action
- **WHEN** D-pad navigation moves between actions, rows, tiles, chips or rail entries
- **THEN** the focused element gets the outline that follows its own shape and radius, neighbours do not move, and the previous element returns to its resting style

#### Scenario: Unavailable or destructive action
- **WHEN** an existing operation makes an action unavailable or a removal action is presented
- **THEN** an unavailable action cannot receive focus or activate, and removal is named explicitly; a focused removal remains unmistakably focused

#### Scenario: Error shown without a red card
- **WHEN** a status, step, row or hero reports a failure
- **THEN** only the failing line, its icon or a badge uses the error colour, the surrounding card keeps its normal surface, and any text placed on an error container uses `#FFDAD6`

#### Scenario: Section colour families
- **WHEN** « Au démarrage », « Mises à jour », « Langue » or « Pause » is shown as a tile or section header
- **THEN** it uses the sun, primary, mint or lilac family respectively, « Détails » stays neutral, and the paused service state uses the night family; each state is also named in text

#### Scenario: Action disappears
- **WHEN** availability or a completed operation removes the focused control
- **THEN** the Remote focus contract selects the current main action, with the authorized-list fallback governed by `client-access`

### Requirement: Information and action composition
Every screen SHALL keep text, controls and the focus outline inside a five-percent safe area; on sub-screens the content SHALL start right of the collapsed rail. A screen with one or two actions SHALL show them as buttons after its information; three or more SHALL use the action grid. Content SHALL wrap or scroll accessibly rather than shrink below the body-text minimum or overlap actions, the rail or the hint bar.

#### Scenario: State-screen layout
- **WHEN** a first-launch step, a « Paramètres » screen, an error or a help page opens
- **THEN** its title and status content come first in reading order and its actions follow as buttons or an action grid, without overlapping the rail or the hint bar

#### Scenario: Remote action column
- **WHEN** a screen with one or two actions opens or its user presses a directional key or Back
- **THEN** initial focus follows the Remote focus contract and existing safety defaults, directions follow the visible action order without wrapping, and Back follows the Remote focus contract

#### Scenario: Return or changed action set
- **WHEN** the user returns from a sub-screen or Android settings, or a state update removes the initiating action
- **THEN** focus returns to that action when present, otherwise to the current main action, without landing on a decorative status, card or the hint bar

#### Scenario: Long content and names
- **WHEN** text enlargement, long application names or a shared group needs more space
- **THEN** identities, warnings and focused controls remain readable and reachable with D-pad scrolling inside the safe area, without truncating essential consent information

### Requirement: Centered permission surface and grouped access rows
Permission requests SHALL use a centered distinct surface with the verified identity, the access explanation and an action grid of four equal choices in this order: « Toujours autoriser », « Jusqu'à la déconnexion », « Jusqu'à l'arrêt de Tsuyu », « Refuser ». « Applications » SHALL group each identity set and its textual status in one row that opens the app's detail page. These SHALL preserve `client-access` semantics and the Remote focus contract.

#### Scenario: Live request succeeds
- **WHEN** a live client calls `Shizuku.requestPermission(requestCode)` and the user chooses one of the three granting choices
- **THEN** the verified identity and any shared group are visible before consent; the matching callback receives PERMISSION_GRANTED and `checkSelfPermission()` observes the grant under `client-access`

#### Scenario: Refusal and remote navigation
- **WHEN** the request opens and the user navigates, refuses or presses Back
- **THEN** « Toujours autoriser » initially holds focus, directions move between the four tiles in reading order without wrapping or leaving the grid, the dimmed rail cannot take focus, and « Refuser » or Back returns to the caller with PERMISSION_DENIED

#### Scenario: Duration choice and return
- **WHEN** the user moves to « Jusqu'à la déconnexion » or « Jusqu'à l'arrêt de Tsuyu » and activates it, or presses Back instead
- **THEN** the chosen duration applies at once from the same surface, with no separate duration screen and no « Choisir la durée » step; Back refuses the request and the caller receives PERMISSION_DENIED

#### Scenario: Missing request or unavailable service
- **WHEN** the client disappears or the service/request cannot be resolved
- **THEN** no authorizing tile remains usable; the screen shows the cause with « Fermer » focused, and closing returns to the caller

#### Scenario: Expired request
- **WHEN** the existing pending-request deadline expires
- **THEN** the surface stops accepting a choice, the surviving client receives denial, and no late activation grants access

#### Scenario: Consent after reboot
- **WHEN** the server restarts after a TV reboot
- **THEN** no old permission surface can confirm a pre-reboot request and `checkSelfPermission()` reflects only the persisted matching decision after reattachment

#### Scenario: List navigation and revocation
- **WHEN** the « Applications » list opens, the user returns from an app's detail page after revoking or resetting its group, or the focused row disappears
- **THEN** the first row initially holds focus, up/down follows visible rows without wrapping, Left at the list edge enters the rail, Back returns Home to the « Applications autorisées » block, and removal selects next row, previous row or the active rail entry in that order; revoked clients observe denial and reset clients stay denied until a new request under `client-access`

#### Scenario: Empty loading or incomplete list operation
- **WHEN** the list is empty, loading, unavailable or holds a group with an incomplete revoke
- **THEN** a readable state replaces any misleading success, a retry action is shown when the list is unavailable, and an incomplete revoke stays visible with « Terminer le retrait » in its detail page rather than a simple refresh

### Requirement: Operation-bound feedback and supporting information
Pending operations SHALL have a visible textual loading state and indeterminate progress without fabricated percentages. Service liveness, boot preparation and attention messages SHALL be visually distinct. Supporting panels SHALL retain mandatory warnings and current verified information without initiating an operation when merely displayed.

#### Scenario: Verified operation completion
- **WHEN** startup or persistence verification completes successfully
- **THEN** progress stops and the corresponding verified textual result appears; boot preparation never substitutes for live service verification

#### Scenario: Refused prerequisite or optional policy
- **WHEN** the user declines debugging, persistence preparation or optional expiry disabling
- **THEN** the presentation retains the owning capability's incomplete or unchanged outcome, without a success badge or a mutation triggered by viewing a panel

#### Scenario: Missing system feature
- **WHEN** settings, a startup facility or a vendor operation is unavailable
- **THEN** its distinct unavailable/unverified result and existing manual guidance or recovery action are visible without relabelling it as verified readiness

#### Scenario: Operation deadline
- **WHEN** the owning operation reaches its bounded deadline
- **THEN** loading ends and actionable error or unverified-outcome text appears, with only the failing line marked in the error colour; a possibly completed global-policy write is reconciled before retry under `boot-persistence`

#### Scenario: Feedback after reboot
- **WHEN** Tsuyu opens after reboot
- **THEN** current observed liveness and preparation results replace any previous progress or cached success, with recovery focused when the last restart failed

#### Scenario: Optional policy navigation
- **WHEN** the expiry explanation opens, the user navigates, leaves or returns
- **THEN** « Garder le réglage actuel » initially holds focus, directions follow the visible actions without edge wrapping, Left at the content edge enters the rail, « Supprimer le délai » never holds default focus, Back preserves policy and restores the initiating action, and a removed control falls back under the Remote focus contract

#### Scenario: Required warnings and technical details
- **WHEN** setup, access, persistence, expiry or help presents explanatory content
- **THEN** it retains the applicable local-network, debugging, group-wide access, process-termination and global-policy warnings from the owning capability; internal protocol names, numeric identifiers and raw policy units are confined to Détails or explicitly labelled technical details rather than the primary explanation

### Requirement: Consistent Tsuyu brand identity
Tsuyu SHALL show its original mascot large in the home hero, on an Expressive cookie shape that appears nowhere else; at the top of the rail without a shape, adding « Tsuyu 梅雨 » when expanded; and centred in empty states and confirmations. The artwork SHALL keep its aspect ratio and colours. Brand decoration SHALL be non-interactive and SHALL NOT replace client identity, consent information or recovery actions.

#### Scenario: Home and secondary branding
- **WHEN** Home or a sub-screen is shown
- **THEN** the mascot appears in the hero or at the top of the rail inside the safe area without taking focus or hiding the screen's main message

#### Scenario: Permission identity remains distinct
- **WHEN** an application requests access
- **THEN** the Tsuyu mark identifies the manager separately from the requesting application's verified name and icon, including all members of a shared group

#### Scenario: Original artwork and constrained space
- **WHEN** the supplied brand export is placed or the available text space changes
- **THEN** only transparent outer padding can be removed from the art, it is not distorted, cropped, recoloured or used as a button, and the identity remains distinct without reducing essential copy below the text minimum

#### Scenario: Paused state
- **WHEN** the service is paused under `manual-service-stop`
- **THEN** the home hero uses the night family with the mascot dimmed, and the pause is also stated in text

### Requirement: Language selection across supported Android versions
Tsuyu SHALL offer system language plus English, French, German, Spanish and Italian from the home « Langue » tile and « Paramètres » › « Langue » on every supported Android version, including before setup. The selected language SHALL apply across all screens and survive process death and reboot. System mode SHALL resolve supported system languages with English fallback; changing language SHALL NOT change access or persistence settings.

#### Scenario: Language selected
- **WHEN** the user selects a supported language on Android 9 or later
- **THEN** the visible screen, the rail, the hint bar and subsequently opened Home, permission, persistence and available update screens use it, with the selected language still focused after recreation

#### Scenario: System language or unsupported locale
- **WHEN** system mode is selected and the system locale changes or contains no supported language
- **THEN** Tsuyu follows the supported system language or falls back to English, says so under the choices, and does not persist that fallback as an explicit language choice

#### Scenario: User leaves without a selection
- **WHEN** the user presses Back without selecting a different language
- **THEN** the current choice remains and focus returns to the initiating « Langue » tile on Home or in « Paramètres »

#### Scenario: Platform locale facility unavailable
- **WHEN** the device runs Android 9–12 without the newer per-app locale facility
- **THEN** the same language choices and persistence are provided without loading or calling that unavailable facility

#### Scenario: Language persistence fails or times out
- **WHEN** storing or applying a selection fails or exceeds its bounded deadline
- **THEN** Tsuyu exposes an actionable error with retry, keeps the last confirmed choice and does not claim the requested choice was saved

#### Scenario: Choice survives reboot
- **WHEN** the app starts after process death or a TV reboot
- **THEN** its first interactive screen uses the saved choice or current system mode rather than requiring the language screen to be opened first

#### Scenario: Android upgrade preserves language
- **WHEN** a device with an explicit Tsuyu language choice upgrades from Android 9–12 to Android 13 or later
- **THEN** that choice is preserved when no newer explicit platform choice exists, and subsequent platform language changes are not overwritten by the old preference

#### Scenario: Language remote navigation
- **WHEN** the language screen opens or the user navigates its choices
- **THEN** the selected choice has initial focus, up/down follows visible order without wrapping, Left enters the rail, Back returns to the initiating tile, and a disappearing focused control falls back under the Remote focus contract

## ADDED Requirements

### Requirement: Home hub
Home SHALL show, without rail or hint bar: a status hero with at most one contextual action, a help button, an « Applications autorisées » block with up to three authorized groups and their real access status, a « Découvrir plus d'applications » banner, and quick tiles « Au démarrage », « Mises à jour », « Langue » and « Pause ». Each block SHALL open the rail section with the same icon and name. Tiles SHALL show state as text, never as a toggle.

#### Scenario: Running service
- **WHEN** Home opens with the service verified running and no attention state
- **THEN** the hero states that Tsuyu watches over the TV with no action, and focus starts on the first authorized-app card, or on the banner when no group is authorized

#### Scenario: Hero action by state
- **WHEN** Home opens before setup, stopped, paused, after a failed start or restart, or opened by a caller under "Return to the opening application"
- **THEN** the hero shows one filled action, « Configurer », « Démarrer », « Reprendre », « Réessayer », « Réparer » or « Revenir à <label> », and that action holds initial focus

#### Scenario: Blocks map to sections
- **WHEN** the user activates an app card, the « Applications autorisées » title, the banner, a quick tile or the help button
- **THEN** the app's detail page, « Applications », « Découvrir », the matching « Paramètres » screen or « Aide » opens respectively; « Pause » opens the stop confirmation of `manual-service-stop`

#### Scenario: Access labels
- **WHEN** an authorized group is shown on Home
- **THEN** its status is one of « Toujours autorisée », « Accès jusqu'à la déconnexion » or « Accès jusqu'à l'arrêt de Tsuyu » from `client-access`; Home never claims an app is connected

#### Scenario: Home navigation
- **WHEN** the user moves with the D-pad on Home
- **THEN** focus moves spatially between the help button, hero action, app cards, banner and tiles without wrapping, and returning from a section restores focus to the block that opened it

#### Scenario: Store build tiles
- **WHEN** Home runs in a store build
- **THEN** the « Mises à jour » tile is absent and spatial navigation skips its place, under `release-distribution`

#### Scenario: Home state after reboot
- **WHEN** Home opens after a TV reboot
- **THEN** the hero, cards and tiles show the current observed service, persistence and access state, not a cached pre-reboot state

### Requirement: Section navigation rail
Every screen except Home SHALL show a navigation rail with « Accueil », « Applications », « Découvrir », « Paramètres » and « Aide », each with the icon of its home block, the active section marked. The rail SHALL stay collapsed to icons while focus is in the content and expand with labels over a 60 % scrim while it has focus. In the first-launch assistant and on consent, its entries SHALL be dimmed and SHALL NOT take focus.

#### Scenario: Enter the rail
- **WHEN** focus is on a control at the content's left edge and the user presses Left
- **THEN** the rail expands over the scrim, focus moves to the active section's entry, and the content stays visible behind the scrim

#### Scenario: Move and choose in the rail
- **WHEN** the rail is expanded and the user presses up, down or center
- **THEN** up/down moves between the five entries without wrapping or changing section; center opens the chosen section's top screen with its initial focus, or Home for « Accueil », and the rail collapses

#### Scenario: Leave the rail
- **WHEN** the rail is expanded and the user presses Right or Back
- **THEN** the rail collapses and focus returns to the content control it came from, or to the screen's main action if that control disappeared

#### Scenario: Active and focused entries
- **WHEN** the rail is expanded
- **THEN** the active section keeps its marked pill and the focused entry carries the focus outline; the mascot and « Tsuyu 梅雨 » at the top are not focusable

#### Scenario: Dimmed rail
- **WHEN** a first-launch step or a permission request is shown
- **THEN** the rail is visible but dimmed, Left at the content edge does nothing, and the hint bar does not offer « Menu »

#### Scenario: Rail after recreation or reboot
- **WHEN** the activity is recreated or Tsuyu reopens after a reboot on a sub-screen
- **THEN** the rail starts collapsed with the current section marked and focus on the restored content control

### Requirement: Remote hint bar
Every screen except Home SHALL show a non-focusable hint bar at the bottom that names the remote keys acting on the current focus: « Menu » for Left when the rail can open, « Parcourir » for the directions, the center key's effect and the Back key's destination. It SHALL update when focus moves between content and rail and use the selected language.

#### Scenario: Focus in the content
- **WHEN** focus is on a list row of a section top screen
- **THEN** the hint bar shows « Menu », « Parcourir », « Ouvrir » and « Retour à l'accueil »

#### Scenario: Focus in the rail
- **WHEN** the rail is expanded
- **THEN** the hint bar shows « Changer de section », « Ouvrir » and « Revenir à la liste »

#### Scenario: Back destination named
- **WHEN** focus is in a detail page, a « Paramètres » screen or a « Dépannage » page
- **THEN** the Back entry names its real destination, such as « Retour à la liste », « Retour aux paramètres » or « Retour au dépannage »

#### Scenario: Keys that do nothing are not shown
- **WHEN** the rail is dimmed or the screen has a single action
- **THEN** « Menu » or « Parcourir » is left out, and the hint bar never takes focus

### Requirement: Action grid
A screen with three or more actions of the same level SHALL present them as equal compact tiles in a grid, each with an icon in an Expressive shape and a label, in reading order. No choice SHALL be placed at a lower level than the others. Tiles SHALL keep the focus contract: initial focus on the screen's main action, spatial moves without wrapping, and no default focus on an unconfirmed destructive action.

#### Scenario: Grid layout
- **WHEN** consent, « Paramètres », « Au démarrage », « Mises à jour » or an app detail page shows three or more actions
- **THEN** they appear as tiles of equal size and level, with any state shown as text under the label

#### Scenario: Grid navigation
- **WHEN** the user presses a direction in the grid
- **THEN** focus moves to the adjacent tile in that direction, stays put at a grid edge except Left at the content edge which follows the rail rules, and never wraps

#### Scenario: Tile becomes unavailable
- **WHEN** an operation makes the focused tile unavailable or removes it
- **THEN** it can no longer take focus or activate and focus moves to the screen's main action, otherwise the first available tile

#### Scenario: Toggle tile
- **WHEN** the user activates a tile that switches a setting
- **THEN** the tile keeps focus and its text shows the new state; no separate toggle control is drawn

### Requirement: First-launch assistant
Before setup, Home SHALL offer « Configurer », which opens a numbered assistant: welcome, developer options, USB debugging, a help screen before the Android dialog, waiting for that dialog, Tsuyu starting, Tsuyu ready with the optional restart-at-boot step, and a final confirmation. Steps SHALL follow `local-start` and `boot-persistence`. First launch SHALL NOT use the word « restaurer ».

#### Scenario: Steps in order
- **WHEN** the user goes through the assistant on a TV where debugging is off
- **THEN** « Bienvenue » leads to « Étape 1 sur 4 » developer options, « Étape 2 sur 4 » USB debugging, « Étape 3 sur 4 » the help screen and the wait for the Android dialog, and « Étape 4 sur 4 » Tsuyu starting then ready, each step detecting its own completion

#### Scenario: Help before the Android dialog
- **WHEN** the assistant reaches authorization
- **THEN** a help screen shows the mascot and a diagram of the Android dialog with « Toujours autoriser » ticked and « Autoriser » highlighted at its position in that dialog; « J'ai compris » holds focus, and only its activation starts the authentication that shows the dialog

#### Scenario: Steps already satisfied
- **WHEN** developer options or USB debugging are already on, or the key is already authorized
- **THEN** the assistant skips those steps without showing them as done by Tsuyu

#### Scenario: User refuses or cancels
- **WHEN** the user refuses the Android dialog, presses « Annuler » while waiting, or leaves a settings step without enabling it
- **THEN** the step stays incomplete with « Redemander l'autorisation » or « Ouvrir les paramètres » focused, and no later step runs

#### Scenario: Setting missing or unknown
- **WHEN** developer settings cannot be opened or debugging state cannot be read
- **THEN** the step explains how to check it manually with « Ouvrir les paramètres » focused, as `local-start` defines

#### Scenario: Step deadline
- **WHEN** a settings check, the Android dialog wait or the start exceeds its deadline
- **THEN** the step stops waiting, names the cause and offers retry with focus

#### Scenario: Back in the assistant
- **WHEN** the user presses Back on a step
- **THEN** the previous step opens with its action focused; Back on « Bienvenue » returns Home with « Configurer » focused; no setting is changed by going back

#### Scenario: Reboot during setup
- **WHEN** the TV reboots before the assistant finished
- **THEN** Home shows the « Configurer » state again and the assistant resumes at the first step whose condition is not met

### Requirement: Help and troubleshooting
« Aide » SHALL explain how Tsuyu works in four short numbered points and open « Dépannage », a list of the existing startup and connection problems, each opening a page with the existing explanation and fix action. « Dépannage » is new navigation over existing recovery content and SHALL NOT add a recovery operation.

#### Scenario: Help navigation
- **WHEN** « Aide » opens from the rail or the home help button
- **THEN** « Dépannage » holds focus, Left enters the rail and Back returns to the initiating control

#### Scenario: Problem list
- **WHEN** « Dépannage » opens
- **THEN** the first problem holds focus, up/down follows the list without wrapping, center opens the problem page and Back returns to « Aide » with « Dépannage » focused

#### Scenario: Problem page
- **WHEN** a problem page opens
- **THEN** it shows the cause in plain words and the fix action that the matching recovery screen already offers, focused; Back returns to the list with that problem focused

#### Scenario: Fix leaves the app or fails
- **WHEN** the fix opens Android settings, another section or fails
- **THEN** returning restores focus to the fix action, and a failure shows its cause from the owning capability with retry

#### Scenario: Current failure
- **WHEN** Home shows a startup failure and the user opens « Aide »
- **THEN** the list is unchanged; the Home hero keeps the direct fix for the current failure
