## MODIFIED Requirements

### Requirement: Remote focus contract
Every Tsuyu screen SHALL give initial focus to its main action, never to a destructive action that runs without confirmation. D-pad moves SHALL follow visible spatial order without wrap-around. Back SHALL return to the screen that opened the current one; choosing a rail entry SHALL reset the path to Home → that section; Back on Home SHALL leave the app; on consent Back SHALL refuse. Returning SHALL restore the initiating control, or the current main action if it is gone.

#### Scenario: Home and guided setup
- **WHEN** Home, a first-launch step, a section screen, a detail page or a help page opens
- **THEN** focus follows "Home hub" on Home, and elsewhere lands on the step action, the screen's main action or its first entry as the owning requirement defines

#### Scenario: Navigation at edges
- **WHEN** the user presses a direction at the first or last available control
- **THEN** focus stays within the visible controls without wrapping or escaping to off-screen content; Left at the content's left edge enters the navigation rail when "Section navigation rail" allows it

#### Scenario: Back and return from settings
- **WHEN** the user presses Back on any screen other than Home and consent, or returns from Android settings or another app
- **THEN** the screen that opened the current one appears, whether a Home block, a section screen or a list, with focus restored to the control that opened it, or to its main action when that control no longer exists

#### Scenario: Opener decides the Back destination
- **WHEN** the user opens an app's detail page from a Home card, or a « Paramètres » screen from a Home tile, then presses Back
- **THEN** Home appears with focus on that card or tile, not the section's list or overview

#### Scenario: Rail entry resets the path
- **WHEN** the user chooses a section in the rail, then presses Back on that section's top screen
- **THEN** Home appears with focus on the block that maps to the section, whatever screens were open before

#### Scenario: Back key replaces return buttons
- **WHEN** a screen of this redesign needs a way back
- **THEN** the remote's Back key provides it, the hint bar names its destination, and the screen shows no separate « Retour » button

#### Scenario: Destructive action never focused by default
- **WHEN** a screen offers an action that removes access, removes a source, disables a setting or deletes a delay without a confirmation step
- **THEN** that action never receives initial or fallback focus; it is focused only when the user moves to it

#### Scenario: Changed state removes focused control
- **WHEN** startup completion or another state transition removes the focused action
- **THEN** focus moves to the new main action or the first remaining visible control without requiring touch

#### Scenario: Nothing focusable in the content
- **WHEN** a screen with a usable rail shows only a loading or empty state with no focusable control
- **THEN** focus rests on the content without a visible mark and the rail stays collapsed; Left opens the rail, Back works, up/down scroll content taller than the screen, and center does nothing; when controls appear, focus moves to the control it left if it is back, otherwise to the usual replacement, unless the user has entered the rail meanwhile

#### Scenario: The rail opens only on request
- **WHEN** the focused action disappears, is replaced or becomes unavailable while its work runs or once it is done
- **THEN** the rail stays collapsed; only Left at the content's left edge opens it

#### Scenario: Home exit
- **WHEN** the user presses Back on Home, including when Home was reached through a rail entry or a caller launch
- **THEN** Tsuyu leaves and the previous application or the TV launcher appears, following "Return to the opening application" on every Android version

### Requirement: Couch-readable localized presentation
Tsuyu SHALL use localized resource strings in its five supported languages (English, French, German, Spanish and Italian), a dark Material 3 Expressive TV interface built from the design-system roles, safe-area padding and at least 16 sp for all text that must be read. Primary text SHALL be short and non-technical. Focus SHALL be visible without resizing; state SHALL be expressed in text, not colour alone. Idle screens SHALL not poll; motion follows "Interface motion".

#### Scenario: Readable stable state
- **WHEN** a screen has no pending operation or state change
- **THEN** it presents a stable textual status in the selected language, visible focus and no refresh or continuous animation; the only idle motion is the home hero mascot's occasional gesture

#### Scenario: Error recovery
- **WHEN** an operation fails
- **THEN** the screen names a likely cause in the selected language and offers a visible recovery action usable with the remote

#### Scenario: Reduced motion
- **WHEN** system animations are disabled
- **THEN** state and focus remain legible without forced motion, focus, state, screen and rail changes apply at once, and the mascot stays still

#### Scenario: Material presentation across journeys
- **WHEN** the user moves between Home, first launch, consent, « Applications », « Découvrir », « Paramètres » and « Aide »
- **THEN** the same design-system colour roles, Figtree typography roles, Expressive shapes, radii and focus treatment apply throughout

#### Scenario: Measurable legibility
- **WHEN** any text is rendered at the reference viewport
- **THEN** all text that must be read is at least 16 sp, only secondary aids such as the hint bar are smaller and never below 12 sp, and text reaches a contrast of at least 4.5:1 against the surface it sits on

#### Scenario: Plain wording
- **WHEN** a title, body text, status or action label is shown outside « Détails » or an explicitly labelled technical detail
- **THEN** it names effects in everyday words without protocol names, numeric identifiers or internal component names, and each string exists in all five languages

### Requirement: Shared visual roles and action states
Tsuyu SHALL present consistent resting, focused, unavailable and destructive action states. Only the focused element SHALL carry focus: usually an outline in the focus role outside its shape plus a soft shadow, without changing its size or colour. The error role SHALL mark only the failing line, icon or badge, never a whole card or hero; text and icons on an error container SHALL use the on-error-container role. Appearance SHALL NOT imply success the owning capability has not verified.

#### Scenario: Focused action
- **WHEN** D-pad navigation moves between actions, rows, tiles, chips or rail entries
- **THEN** the focused element gets the outline that follows its own shape and radius, neighbours do not move, and the previous element returns to its resting style

#### Scenario: Focused button without a background
- **WHEN** focus is on « Tout voir », « Tous les paramètres », « Gérer les sources » or another button drawn without a background
- **THEN** its label, not its icon, is underlined and takes the focus role, with no outline, shadow or size change

#### Scenario: Unavailable or destructive action
- **WHEN** an existing operation makes an action unavailable or a removal action is presented
- **THEN** an unavailable action cannot receive focus or activate, and removal is named explicitly; a focused removal remains unmistakably focused

#### Scenario: Error shown without a red card
- **WHEN** a status, step, row or hero reports a failure
- **THEN** only the failing line, its icon or a badge uses the error role, the surrounding card keeps its normal surface, and any text placed on an error container uses the on-error-container role

#### Scenario: Section colour families
- **WHEN** « Au démarrage », « Mises à jour », « Langue » or « Pause » is shown as a tile or section header
- **THEN** it uses the sun, primary, mint or lilac family respectively, « Détails » stays neutral, and the paused service state uses the night family; each state is also named in text

#### Scenario: Action disappears
- **WHEN** availability or a completed operation removes the focused control
- **THEN** the Remote focus contract selects the current main action, with the « Applications » fallback governed by `client-access`

### Requirement: Information and action composition
Every screen SHALL keep text, controls and the focus outline inside a five-percent safe area; on screens with a rail the content SHALL start right of the collapsed rail. A screen SHALL show one or two actions as buttons after its information and three or more choices of the same kind as the action grid. Content SHALL wrap or scroll accessibly rather than shrink below the text minimum or overlap other text, actions, the rail or the hint bar.

#### Scenario: State-screen layout
- **WHEN** a first-launch step, a « Paramètres » screen, an error or a help page opens
- **THEN** its title and status content come first in reading order and its actions follow as buttons or an action grid, without overlapping the rail or the hint bar

#### Scenario: Content taller than the screen
- **WHEN** wrapped text, a longer translation or a long list makes the content taller than the space above the hint bar
- **THEN** each block grows with its text and pushes the next one down, the content scrolls as focus moves or, with nothing further to focus, on up and down, a partly visible block shows that more follows, and the rail and hint bar stay in place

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
Permission requests SHALL use a centered distinct surface with the verified identity, the access explanation and an action grid of four equal choices in this order: « Toujours autoriser », « Jusqu'à la fermeture de l'application », « Jusqu'à l'arrêt de Tsuyu », « Refuser ». « Applications » SHALL show each access group, its identities and its textual status in one row that opens the group's detail page. These SHALL preserve `client-access` semantics and the Remote focus contract.

#### Scenario: Live request succeeds
- **WHEN** a live client calls `Shizuku.requestPermission(requestCode)` and the user chooses one of the three granting choices
- **THEN** the verified identity and any shared group are visible before consent; the matching callback receives PERMISSION_GRANTED and `checkSelfPermission()` observes the grant under `client-access`

#### Scenario: Refusal and remote navigation
- **WHEN** the request opens and the user navigates, refuses or presses Back
- **THEN** « Toujours autoriser » initially holds focus, directions move between the four tiles in reading order without wrapping or leaving the grid, the dimmed rail cannot take focus, and « Refuser » or Back returns to the caller with PERMISSION_DENIED

#### Scenario: Duration choice and return
- **WHEN** the user moves to « Jusqu'à la fermeture de l'application » or « Jusqu'à l'arrêt de Tsuyu » and activates it, or presses Back instead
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
- **WHEN** the « Applications » list opens, the user returns from a detail page after revoking or resetting a group, or the focused row disappears
- **THEN** focus, edges and fallback follow "Authorized apps and effective revocation" in `client-access`; revoked clients observe denial and reset clients stay denied until a new request

#### Scenario: Empty loading or incomplete list operation
- **WHEN** the list is empty, loading, unavailable or holds a group with an incomplete revoke
- **THEN** a readable state replaces any misleading success, and the retry and « Terminer le retrait » actions are those `client-access` defines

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
- **THEN** loading ends and actionable error or unverified-outcome text appears, with only that line coloured under "Status colours"; a possibly completed global-policy write is reconciled before retry under `boot-persistence`

#### Scenario: Feedback after reboot
- **WHEN** Tsuyu opens after reboot
- **THEN** current observed liveness and preparation results replace any previous progress or cached success, with recovery focused when the last restart failed

#### Scenario: Optional policy navigation
- **WHEN** the expiry explanation opens, the user navigates, leaves or returns
- **THEN** « Garder le réglage actuel » initially holds focus, directions follow the visible actions without edge wrapping, Left at the content edge enters the rail, « Supprimer le délai » never holds default focus, Back preserves policy and returns to « Au démarrage » with its expiry entry focused, and a removed control falls back under the Remote focus contract

#### Scenario: Required warnings and technical details
- **WHEN** setup, access, persistence, expiry or help presents explanatory content
- **THEN** it retains the applicable local-network, debugging, group-wide access, process-termination and global-policy warnings from the owning capability; internal protocol names, numeric identifiers and raw policy units are confined to Détails or explicitly labelled technical details rather than the primary explanation

### Requirement: Consistent Tsuyu brand identity
Tsuyu SHALL show its original mascot large in the home hero, on an Expressive cookie shape that appears nowhere else; at the top of the rail without a shape, adding « Tsuyu 梅雨 » when expanded; centred in empty states and confirmations; and beside the author credit. The artwork SHALL keep its aspect ratio and colours. Brand decoration SHALL be non-interactive and SHALL NOT replace client identity, consent information or recovery actions.

#### Scenario: Home and secondary branding
- **WHEN** Home or a screen with a rail is shown
- **THEN** the mascot appears in the hero or at the top of the rail inside the safe area without taking focus or hiding the screen's main message

#### Scenario: Permission identity remains distinct
- **WHEN** an application requests access
- **THEN** the Tsuyu mark identifies the manager separately from the requesting application's verified name and icon, including all members of a shared group

#### Scenario: Original artwork and constrained space
- **WHEN** the supplied brand export is placed or the available text space changes
- **THEN** only transparent outer padding can be removed from the art, it is not distorted, cropped, recoloured or used as a button, and the identity remains distinct without reducing essential copy below the text minimum

#### Scenario: Paused state
- **WHEN** the service is paused under "Explicit service shutdown and resume" in `local-start`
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
- **THEN** the current choice remains and focus returns to the « Langue » tile that opened the screen, on Home or in « Paramètres »

#### Scenario: Platform locale facility unavailable
- **WHEN** the device runs Android 9–12 without the newer per-app locale facility
- **THEN** the same language choices and persistence are provided without loading or calling that unavailable facility

#### Scenario: Language persistence fails or times out
- **WHEN** storing or applying a selection fails or exceeds its bounded deadline
- **THEN** Tsuyu exposes an actionable error with retry/Back, keeps the last confirmed choice and does not claim the requested choice was saved

#### Scenario: Choice survives reboot
- **WHEN** the app starts after process death or a TV reboot
- **THEN** its first interactive screen uses the saved choice or current system mode rather than requiring the language screen to be opened first

#### Scenario: Android upgrade preserves language
- **WHEN** a device with an explicit Tsuyu language choice upgrades from Android 9–12 to Android 13 or later
- **THEN** that choice is preserved when no newer explicit platform choice exists, and subsequent platform language changes are not overwritten by the old preference

#### Scenario: Language remote navigation
- **WHEN** the language screen opens or the user navigates its choices
- **THEN** the selected choice has initial focus, up/down follows the vertical list without wrapping, Left enters the rail, Back returns to the opener under the Remote focus contract, and a disappearing focused control falls back under that contract

## ADDED Requirements

### Requirement: Status colours
A state SHALL use the error role when an action failed or Tsuyu cannot work until it is fixed, and the sun role when something is unconfirmed, in progress or worth attention while Tsuyu still works. The same state SHALL have the same colour in a list, on its own page, on Home and in « Dépannage ». This rule SHALL apply to states only, not to section families, app avatars or actions.

#### Scenario: Failure
- **WHEN** an app could not connect, a stop could not be confirmed, « Au démarrage » shows « Démarrage non vérifié » after a known failure, or the TV must confirm Tsuyu again
- **THEN** the state's icon, badge or line uses the error role

#### Scenario: Attention while Tsuyu works
- **WHEN** a check is running, a catalog refresh failed while a saved list is shown, saved settings were lost to a problem, a temporary access ended, an app was refused, an automatic update is blocked, or « Dépannage » lists « Démarrage non confirmé », whose outcome is unknown
- **THEN** the state's icon, badge or line uses the sun role, never the error role

#### Scenario: Same state on two screens
- **WHEN** the user opens an item whose state is coloured in a list
- **THEN** its page shows that state in the same colour, with the same meaning in text

#### Scenario: Colours that are not states
- **WHEN** the « Au démarrage » section, an app avatar or « Retirer l'accès » uses the sun or error role
- **THEN** it says nothing about a state, and any state next to it is named in text with its own colour

### Requirement: Problem messages
A problem message SHALL say in one or two short everyday sentences what happened and what the user can do, if anything. It SHALL describe a problem, never a choice made by Tsuyu. It SHALL NOT mention keys, files, error codes or network terms, nor advise reinstalling Tsuyu. Technical causes SHALL appear only in « Détails ». Every message SHALL exist in the five languages with the same meaning.

#### Scenario: Technical cause
- **WHEN** an operation fails with a cause that only has a technical name
- **THEN** the screen states its effect and the next step in everyday words, and « Détails » may name the cause

#### Scenario: Problem without user action
- **WHEN** nothing is expected from the user
- **THEN** the message only says what happened, without an instruction or a button

#### Scenario: Any language
- **WHEN** a problem message is shown in English, French, German, Spanish or Italian
- **THEN** it follows the same rules and addresses the user as the rest of the app does in that language

### Requirement: Author credit
« Détails » SHALL end with a quiet « À propos » card showing the mascot, « Tsuyu », « Créée par Sygix » and github.com/Sygix, with one action, « Afficher le QR code ». The action SHALL open a page with the QR code of https://github.com/Sygix and the address as text. The card SHALL appear in every state of « Détails » without taking initial focus from its main action, and its strings SHALL exist in the five languages.

#### Scenario: Card in « Détails »
- **WHEN** « Détails » opens while Tsuyu is running, stopped, paused or its stop is unconfirmed
- **THEN** the main action for that state holds initial focus, down reaches « Afficher le QR code » without wrapping, and the rest of the card takes no focus

#### Scenario: QR code page
- **WHEN** the user activates « Afficher le QR code »
- **THEN** a page shows the QR code with focus on it, the credit, the address and how to scan it; Left enters the rail, the other directions keep focus, and no browser opens

#### Scenario: Back from the QR code
- **WHEN** the user presses Back on that page
- **THEN** « Détails » appears with « Afficher le QR code » focused, or its main action if the card is not available

#### Scenario: QR code cannot be drawn
- **WHEN** the QR code is still being prepared or cannot be drawn
- **THEN** a placeholder or a short message takes its place and its focus, and the address stays readable

### Requirement: Interface motion
Focus moves, state changes and screen changes SHALL use short transitions that never delay remote input. Idle screens SHALL not animate, except for the home hero mascot's occasional gesture. All motion SHALL respect the system animation scale and SHALL never be the only sign of a state.

#### Scenario: Focus moves
- **WHEN** focus moves from one element to another
- **THEN** the outline and its glow, or the underline of a button without a background, fade from the first to the second, and neither element changes size; only the label of a button without a background changes colour

#### Scenario: Remote input during a transition
- **WHEN** the user presses a direction, center or Back while a focus, state or screen transition is running
- **THEN** the press acts at once on the current focus or screen, and is neither dropped nor delayed until the transition ends

#### Scenario: Mascot reacts to a state change
- **WHEN** the home hero is visible and Tsuyu is paused, resumed or verified as started
- **THEN** the mascot plays one short reaction (falling asleep, waking up or rejoicing) while the hero changes family, then rests; the state text changes at once and does not wait for the reaction

#### Scenario: Mascot at rest
- **WHEN** the home hero stays visible with no state change
- **THEN** the mascot makes one short gesture from time to time, with still pauses much longer than the gesture; it makes none while the screen is not visible or while Tsuyu is paused, and the gesture never moves focus or layout

### Requirement: Home hub
Home SHALL show, without rail or hint bar: a status hero, a help button, an « Applications autorisées » block, a « Découvrir plus d'applications » banner, the quick tiles « Au démarrage », « Mises à jour », « Langue » and « Pause », and « Tous les paramètres » in the tiles' header. The hero SHALL show the single main action the owning capability defines for the current state; a second action SHALL appear only while the Android dialog is awaited. Tiles SHALL show state as text, never as a switch.

#### Scenario: Running service
- **WHEN** Home opens with the service verified running and no attention state or caller return
- **THEN** the hero states that Tsuyu watches over the TV and has no action, and focus starts on the first app card, or on the « Découvrir plus d'applications » banner when no app card is shown

#### Scenario: Before the first verified start
- **WHEN** Tsuyu has never verified a running server since installation
- **THEN** the hero shows « Configurer » with focus, and activating it opens the first-launch assistant; first setup counts as done once a start is verified

#### Scenario: Start, stop and recovery states after setup
- **WHEN** first setup is done and the service is stopped, paused, checking, starting, stopping, or a start or restart failed
- **THEN** the hero states the state in text and shows its one action with focus: « Démarrer », « Reprendre », « Actualiser », « Annuler », none while stopping, « Réessayer » or « Réparer »; « Réparer » opens « Au démarrage »; these flows stay on Home and its screens, never in the assistant

#### Scenario: Waiting for the Android dialog
- **WHEN** a start from the hero waits for the Android debugging dialog
- **THEN** the hero shows « Redemander l'autorisation » with focus and « Annuler » next to it, or after it when both do not fit; when the focus was on « Annuler » or on the action that started the wait, it is and stays on « Annuler », and Back cancels the wait as « Annuler » does

#### Scenario: Android asks again
- **WHEN** a start from the hero waits for that dialog although Tsuyu had already been authorized or started on this TV
- **THEN** a small notice in the header says that Android must authorize Tsuyu again; the hero keeps its instructions and actions, and the notice is absent when Tsuyu has no record of an earlier authorization or start

#### Scenario: Stop not verified or pause not saved
- **WHEN** the stop cannot be verified, the pause cannot be saved, or the service runs but its pause could not be lifted
- **THEN** the hero explains which of the three happened, with « Vérifier l'état » focused for an unverified stop and « Réessayer » otherwise, following `local-start` and `boot-persistence`, and never starts a second server

#### Scenario: Settings cannot be opened
- **WHEN** a hero action needs Android settings and they cannot be opened
- **THEN** the hero explains how to open them by hand and keeps « Réessayer » focused, as "Guided debugging setup" in `local-start` defines

#### Scenario: Authorization required
- **WHEN** the last authorization refresh reported that the TV must confirm Tsuyu again
- **THEN** the hero says so with « Renouveler l'autorisation » focused, which opens « Au démarrage » with its renewal action focused under `boot-persistence`

#### Scenario: Notices
- **WHEN** Tsuyu was updated, an automatic update is blocked, or an app could not connect
- **THEN** the hero body or the matching tile shows « Mis à jour vers X » once, « Bloquée » on « Mises à jour », or a sentence asking to reopen the app; a notice never replaces the hero's main action or takes focus, and the header shows one at a time: Android asking again, then lost settings, then the update, which waits for its turn

#### Scenario: Caller return
- **WHEN** another app opened Tsuyu and "Return to the opening application" offers « Revenir à <label> »
- **THEN** it is the hero's single action and holds initial focus

#### Scenario: Apps block contents
- **WHEN** the service runs and the access list loads
- **THEN** the block shows up to three authorized groups, each with its real status « Toujours autorisée », « Jusqu'à la fermeture » or « Jusqu'à l'arrêt de Tsuyu », and never claims an app is connected

#### Scenario: Apps block without data
- **WHEN** no group is authorized, the service is stopped or paused, or the list lookup times out
- **THEN** the block states « Aucune application pour l'instant », that Tsuyu must run to show them, or that the list is unavailable, shows no stale card, and keeps « Tout voir »

#### Scenario: Blocks map to sections
- **WHEN** the user activates an app card, « Tout voir », the banner, a tile, « Tous les paramètres » or the help button
- **THEN** the group's detail page, « Applications », « Découvrir », « Paramètres » › « Au démarrage », › « Mises à jour » or › « Langue », the « Paramètres » overview, or « Aide » opens; « Pause » follows "Explicit service shutdown and resume" in `local-start`

#### Scenario: Home navigation
- **WHEN** the user moves with the D-pad on Home
- **THEN** focus moves spatially between the help button, hero actions, app cards, « Tout voir », banner, « Tous les paramètres » and tiles without wrapping, and returning from a screen restores focus to the block that opened it

#### Scenario: Store build tiles
- **WHEN** Home runs in a store build
- **THEN** the « Mises à jour » tile is absent and spatial navigation skips its place, under `release-distribution`

#### Scenario: Home state after reboot
- **WHEN** Home opens after a TV reboot
- **THEN** the hero, block and tiles show the current observed service, persistence and access state, not a cached pre-reboot state

### Requirement: Lost settings notice
When authorizations, startup settings or added sources restarted from empty because their storage was damaged, Home SHALL show one very short notice in its header. It SHALL say that a problem erased them, never that Tsuyu reset them. Tsuyu SHALL remember only that each of them was lost. The notice SHALL disappear once the user leaves Home after seeing it, and SHALL NOT take focus or replace the hero.

#### Scenario: One loss
- **WHEN** Home opens after one of the three was lost, even if that happened in the background
- **THEN** the notice names what was lost, initial focus is the same as without it, and the tile or block shows the real state; after lost authorizations, the hero does not say that no app has asked yet

#### Scenario: Several losses
- **WHEN** more than one was lost before Home was shown
- **THEN** a single notice says that a problem erased several settings

#### Scenario: Notice disappears
- **WHEN** Home showed the notice and the user opens another screen, presses Back or goes to another app
- **THEN** the notice is gone when Home is shown again, and it returns only after a new loss

#### Scenario: Loss not seen yet
- **WHEN** the TV reboots or Tsuyu stops before Home showed the notice
- **THEN** the next opening of Home shows it

#### Scenario: Record cannot be read or cleared
- **WHEN** the record of the loss cannot be read or cleared within its deadline
- **THEN** Home works normally without the notice, or shows it once more at a later opening; no service, access or startup operation depends on it

#### Scenario: Temporary read failure
- **WHEN** one of these settings cannot be read but was not erased
- **THEN** this notice is not shown and the owning screen reports the failure

### Requirement: Section navigation rail
Every screen except Home SHALL show a rail with « Accueil », « Applications », « Découvrir », « Paramètres » and « Aide », each with the icon of its home block, the active section marked. It SHALL stay collapsed to icons while focus is in the content and expand with labels over a 60 % scrim while it has focus. On consent and in the first-launch assistant it SHALL be dimmed and SHALL NOT take focus, so focus cannot leave the request or the assistant.

#### Scenario: Enter the rail
- **WHEN** focus is on a control at the content's left edge and the user presses Left
- **THEN** the rail expands over the scrim, focus moves to the active section's entry, and the content stays visible behind the scrim

#### Scenario: Move and choose in the rail
- **WHEN** the rail is expanded and the user presses up, down or center
- **THEN** up/down moves between the five entries without wrapping or changing section; center opens the chosen section's top screen with its initial focus, or Home for « Accueil », resets the path under the Remote focus contract and collapses the rail

#### Scenario: Leave the rail
- **WHEN** the rail is expanded and the user presses Right or Back
- **THEN** the rail collapses and focus returns to the content control it came from, or to the screen's main action if that control disappeared

#### Scenario: Active and focused entries
- **WHEN** the rail is expanded
- **THEN** the active section keeps its marked pill and the focused entry carries the focus outline; the mascot and « Tsuyu 梅雨 » at the top are not focusable

#### Scenario: Dimmed rail
- **WHEN** a first-launch step or a permission request is shown
- **THEN** the rail is visible but dimmed, Left at the content edge does nothing, and the hint bar does not offer « Menu »

### Requirement: Remote hint bar
Every screen except Home SHALL show a non-focusable hint bar at the bottom naming the remote keys that act on the current focus: « Menu » for Left when the rail can open, « Parcourir » for the directions, the center key's effect and the destination of Back. It SHALL update when focus moves between content and rail and use the selected language.

#### Scenario: Focus in the content
- **WHEN** focus is on a row of a section's top screen
- **THEN** the hint bar shows « Menu », « Parcourir », « Ouvrir » and « Retour à l'accueil »

#### Scenario: Focus in the rail
- **WHEN** the rail is expanded
- **THEN** the hint bar shows « Changer de section », « Ouvrir » and « Fermer le menu »

#### Scenario: Back destination follows the opener
- **WHEN** focus is in a detail page, a « Paramètres » screen, a « Dépannage » page, a first-launch step or consent
- **THEN** the Back entry names where Back really goes: « Retour à la liste », « Retour aux paramètres » or « Retour à l'accueil » depending on the opener, « Retour aux détails », « Retour au dépannage », « Étape précédente », or « Refuser »

#### Scenario: Keys that do nothing are not shown
- **WHEN** the rail is dimmed or the screen has a single action
- **THEN** « Menu » or « Parcourir » is left out, and the hint bar never takes focus

### Requirement: Action grid
A screen with three or more choices of the same kind SHALL present them as equal compact tiles in a grid, each with an icon in an Expressive shape and a label, in reading order, with no choice placed at a lower level than the others. Lists, language choices and Home tiles SHALL NOT use it. Initial and fallback focus SHALL go to the screen's main action and never to a destructive tile.

#### Scenario: Grid layout
- **WHEN** consent, the « Paramètres » overview, « Au démarrage », « Mises à jour » or an app detail page shows three or more choices of the same kind
- **THEN** they appear as tiles of equal size and level, with any state shown as text under the label

#### Scenario: Grid navigation
- **WHEN** the user presses a direction in the grid
- **THEN** focus moves to the adjacent tile in that direction, stays put at a grid edge except Left at the content edge which follows the rail rules, and never wraps

#### Scenario: Tile becomes unavailable
- **WHEN** an operation makes the focused tile unavailable or removes it
- **THEN** it can no longer take focus or activate and focus moves to the screen's main action, otherwise the first available non-destructive tile

#### Scenario: Toggle tile
- **WHEN** the user activates a tile that switches a setting
- **THEN** the tile keeps focus and its text shows the new state; no separate switch control is drawn

### Requirement: First-launch assistant
Before the first verified start, « Configurer » SHALL open a numbered assistant: welcome, developer options, USB debugging, a help screen before the Android dialog, the wait for that dialog, Tsuyu starting, Tsuyu ready with the optional restart-at-boot step, and a final confirmation. Steps SHALL follow `local-start` and `boot-persistence`, and the counter SHALL count only the steps shown. First-launch strings SHALL NOT use the word « restaurer » in any language.

#### Scenario: Steps in order
- **WHEN** the user goes through the assistant on a TV where debugging is off
- **THEN** « Bienvenue » leads to developer options, USB debugging, the help screen and the wait for the Android dialog, then Tsuyu starting and ready, each step detecting its own completion and showing « Étape n sur m » where m counts only the steps that will be shown

#### Scenario: Help before the Android dialog
- **WHEN** the assistant reaches authorization and Tsuyu has never recorded a successful authentication
- **THEN** a help screen shows the mascot and a diagram of the Android dialog with « Toujours autoriser » ticked and « Autoriser » highlighted at its position in that dialog; the text names « Autoriser » without stating where it is; « J'ai compris » holds focus, and only its activation starts the authentication that shows the dialog

#### Scenario: Steps already satisfied
- **WHEN** developer options or USB debugging are already on, or a successful authentication is already recorded
- **THEN** the assistant skips those steps and the help screen without showing them as done by Tsuyu, and Back skips them too

#### Scenario: Android asks again in the assistant
- **WHEN** the wait for the Android dialog opens although a successful authentication is already recorded
- **THEN** it adds one sentence saying that Android must authorize Tsuyu again; a normal first launch never shows it, and focus and actions are unchanged

#### Scenario: User refuses or cancels
- **WHEN** the user refuses the Android dialog, presses « Annuler » or Back while waiting, or leaves a settings step without enabling it
- **THEN** the wait stops, the step stays incomplete with « Redemander l'autorisation » or « Ouvrir les paramètres » focused, and no later step runs

#### Scenario: Setting missing or unknown
- **WHEN** developer settings cannot be opened or debugging state cannot be read
- **THEN** the step explains how to check it by hand with « Ouvrir les paramètres » focused, as `local-start` defines

#### Scenario: Step deadline
- **WHEN** a settings check, the Android dialog wait or the start exceeds its deadline
- **THEN** the step stops waiting, names the cause and offers retry with focus

#### Scenario: Back in the assistant
- **WHEN** the user presses Back on a step before the service runs
- **THEN** the previous shown step opens with its action focused, Back on « Bienvenue » returns Home with « Configurer » focused, and going back changes no setting

#### Scenario: Back once the service runs
- **WHEN** the user presses Back on « Tsuyu est prêt », the optional restart-at-boot step or the final confirmation
- **THEN** Home opens in its running state; persistence stays as last verified and no mutation starts

#### Scenario: Preparation in progress
- **WHEN** the optional step's preparation runs
- **THEN** the screen shows progress with no focusable control, Back is held until the bounded operation ends, and focus then goes to the result step's main action

#### Scenario: Final step
- **WHEN** the user enabled restart at boot and preparation succeeded, or chose « Plus tard »
- **THEN** « Tout est prêt » offers « Aller à l'accueil », or « Revenir à <label> » when "Return to the opening application" applies, with focus; « Plus tard » goes straight to Home, where the same caller return is the hero action

#### Scenario: Reboot during setup
- **WHEN** the TV reboots before the first verified start
- **THEN** Home shows « Configurer » again and the assistant resumes at the first step whose condition is not met

### Requirement: Help and troubleshooting
« Aide » SHALL explain how Tsuyu works in four short numbered points and open « Dépannage », a list of eight existing startup and connection problems. Each problem page SHALL explain the cause in plain words and link to the screen that owns its fix; it SHALL run no recovery operation itself. « Dépannage » is new navigation over existing recovery content.

#### Scenario: Help navigation
- **WHEN** « Aide » opens from the rail or the home help button
- **THEN** « Dépannage » holds focus, Left enters the rail and Back returns to the opener

#### Scenario: Problem list
- **WHEN** « Dépannage » opens
- **THEN** it lists « Impossible d'ouvrir les paramètres », « Débogage USB introuvable », « La TV ne reconnaît plus Tsuyu », « La TV a refusé la connexion », « La TV n'a pas répondu à temps », « Vérification déjà en cours », « Démarrage non confirmé » and « Une application n'a pas pu se connecter »; the first holds focus, up/down does not wrap, Back returns to « Aide » with « Dépannage » focused

#### Scenario: Authorization asked again
- **WHEN** the user opens « La TV ne reconnaît plus Tsuyu »
- **THEN** the page says that after a problem Android must authorize Tsuyu again, and that accepting the TV's request, with « Toujours autoriser » ticked, is enough; it does not mention a key or a reinstall

#### Scenario: Problem page links to the owner
- **WHEN** a problem page opens
- **THEN** its single focused link opens Android settings for the first two problems, Home for the five startup problems, where the hero holds the fix, or « Applications » for the last; Back returns to the list with that problem focused

#### Scenario: Link target unavailable
- **WHEN** Android settings cannot be opened from a problem page
- **THEN** the page explains how to open them by hand and keeps the link focused; nothing is changed on the TV

#### Scenario: Current failure
- **WHEN** Home shows a startup failure and the user opens « Aide »
- **THEN** the list is unchanged, and the Home hero keeps the direct fix for the current failure
