# tv-navigation Specification

## Purpose

Provide a readable, predictable remote-only TV interface with consistent focus, safe areas and recoverable navigation across Tsuyu screens.

## Requirements

### Requirement: Remote focus contract
Every Tsuyu screen SHALL define initial focus on its main action, except permission confirmation which SHALL initially focus refusal. D-pad moves SHALL follow visible spatial order without edge wrap-around. Back SHALL leave a sub-screen or exit home, and return navigation SHALL restore the initiating control or the current main action if it disappeared.

#### Scenario: Home and guided setup
- **WHEN** home, a setup step, an error or help opens
- **THEN** focus is on enable/start/retry, the step action, recovery or the help return action respectively

#### Scenario: Navigation at edges
- **WHEN** the user presses a direction at the first or last available control
- **THEN** focus stays within the visible controls without wrapping or escaping to off-screen content

#### Scenario: Back and return from settings
- **WHEN** the user presses Back in setup/help or returns from system settings
- **THEN** the previous screen appears with focus restored to its initiating control, or its main action when the control no longer exists

#### Scenario: Changed state removes focused control
- **WHEN** startup completion or another state transition removes the focused action
- **THEN** focus moves to the new main action or the first remaining visible control without requiring touch

#### Scenario: Home exit
- **WHEN** the user presses Back on home
- **THEN** Tsuyu exits to the previous application or TV launcher

### Requirement: Couch-readable localized presentation
Tsuyu SHALL use localized resource strings in its five supported languages (English, French, German, Spanish and Italian), a dark Material 3 TV interface, safe-area padding and body text of at least 16 sp. Focus SHALL be visible without layout resizing; service state SHALL be expressed in text rather than color alone. Idle screens SHALL not animate or poll continuously, and transitions SHALL respect system animation scale.

#### Scenario: Readable stable state
- **WHEN** a screen has no pending operation or state change
- **THEN** it presents a stable textual status in the selected language, visible focus and no repeating animation or refresh

#### Scenario: Error recovery
- **WHEN** an operation fails
- **THEN** the screen names a likely cause in the selected language and offers a visible recovery action usable with the remote

#### Scenario: Reduced motion
- **WHEN** system animations are disabled
- **THEN** state and focus remain legible without forced motion

#### Scenario: Material presentation across journeys
- **WHEN** the user moves between home, setup, access, persistence, expiry, help, details and recovery
- **THEN** the same blue/navy visual roles, typography hierarchy, rounded surfaces and focused-action treatment apply throughout

### Requirement: Shared visual roles and action states
Tsuyu SHALL present consistent resting, focused, unavailable and destructive action states across existing screens. Only the currently focused action SHALL carry the focus treatment. Attention statuses SHALL pair their visual treatment with readable text. Appearance SHALL NOT imply a permission or operation succeeded without the owning capability's verification.

#### Scenario: Focused action
- **WHEN** D-pad navigation moves between actions
- **THEN** the focused action uses the shared pale-blue container and contrasting label with a slight scale that does not reflow its neighbours; the previous action returns to its resting style

#### Scenario: Unavailable or destructive action
- **WHEN** an existing operation makes an action unavailable or a revoke action is presented
- **THEN** an unavailable action cannot receive focus or activate, and removal is named explicitly; a focused revoke remains unmistakably focused

#### Scenario: Action disappears
- **WHEN** availability or a completed operation removes the focused control
- **THEN** the Remote focus contract selects the current main action, with the authorized-list fallback governed by `client-access`

### Requirement: Information and action composition
State screens SHALL place explanatory content on the left and a vertically ordered action column on the right at the reference TV viewport. Text, controls and focus enlargement SHALL remain inside a five-percent safe area. Content SHALL wrap or scroll accessibly rather than shrink below the established body-text minimum or overlap actions.

#### Scenario: State-screen layout
- **WHEN** home, setup, persistence, expiry, help, details or recovery opens
- **THEN** its title and explanatory/status content form a left information hierarchy and its existing actions form a separate right column, with no additional navigation destination

#### Scenario: Remote action column
- **WHEN** a state screen opens or its user presses a directional key or Back
- **THEN** initial focus follows the Remote focus contract and existing safety defaults, up/down follows the visible action order, left/right and column edges do not wrap, and Back exits home or returns to the previous screen

#### Scenario: Return or changed action set
- **WHEN** the user returns from an app sub-screen or Android settings, or a state update removes the initiating action
- **THEN** focus returns to that action when present, otherwise to the current main action without escaping to a decorative status or panel

#### Scenario: Long content and names
- **WHEN** text enlargement, long application names or a shared group needs more space
- **THEN** identities, warnings and focused controls remain readable and reachable with D-pad scrolling inside the safe area, without truncating essential consent information

### Requirement: Centered permission surface and grouped access rows
Permission requests SHALL use a centered distinct surface containing verified identity, access explanation and horizontal refusal/duration actions. The duration screen SHALL show all three choices in a vertical action list. « Accès des applications » SHALL group each identity set, textual status and single visible action in one row surface. These compositions SHALL preserve `client-access` semantics and the Remote focus contract.

#### Scenario: Live request succeeds
- **WHEN** a live client calls `Shizuku.requestPermission(requestCode)` and the user chooses a grant duration
- **THEN** the verified identity and any shared group are visible before consent; the matching callback receives PERMISSION_GRANTED and `checkSelfPermission()` observes the grant under `client-access`

#### Scenario: Refusal and remote navigation
- **WHEN** the request opens and the user navigates or refuses
- **THEN** Refuser initially holds focus, left/right reaches only the opposite action without wrapping, up/down stays within the decision, and refusal or Back returns to the caller with PERMISSION_DENIED

#### Scenario: Duration choice and return
- **WHEN** the user opens duration selection, navigates its edges or returns from it
- **THEN** the shortest duration is initially focused, followed by the duration until Tsuyu stops and the permanent choice; up/down does not wrap, left/right stays within the list, Back restores focus to « Choisir la durée », and an invalidated screen follows the missing-request rule

#### Scenario: Missing request or unavailable service
- **WHEN** the client disappears or the service/request cannot be resolved
- **THEN** no authorizing action remains usable; dismissal returns to the caller or a non-authorizing recovery action receives focus

#### Scenario: Expired request
- **WHEN** the existing pending-request deadline expires
- **THEN** the surface stops accepting confirmation, the surviving client receives denial, and no late activation grants access

#### Scenario: Consent after reboot
- **WHEN** the server restarts after a TV reboot
- **THEN** no old permission surface can confirm a pre-reboot request and `checkSelfPermission()` reflects only the persisted matching decision after reattachment

#### Scenario: List navigation and revocation
- **WHEN** the list opens, the user revokes or resets a group or the focused row disappears
- **THEN** the first row action initially holds focus, up/down follows visible rows without wrapping, left/right cannot leave its action, Back returns home to the list entry, and removal selects next row, previous row or return in that order; revoked clients observe denial and reset clients stay denied until a new request under `client-access`

#### Scenario: Empty loading or incomplete list operation
- **WHEN** the list is empty, loading, unavailable or has an incomplete revoke or reset
- **THEN** a readable state replaces any misleading success, the existing return/retry action remains reachable, and retry of incomplete cleanup remains a revoke retry rather than a simple refresh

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
- **THEN** loading ends and actionable error or unverified-outcome text appears; a possibly completed global-policy write is reconciled before retry under `boot-persistence`

#### Scenario: Feedback after reboot
- **WHEN** Tsuyu opens after reboot
- **THEN** current observed liveness and preparation results replace any previous progress or cached success, with recovery focused when the last restart failed

#### Scenario: Optional policy navigation
- **WHEN** the expiry explanation opens, the user navigates, leaves or returns
- **THEN** keeping the policy initially holds focus, up/down follows the right action column without edge wrapping, left/right stays in the column, Back preserves policy and restores the initiating action, and a removed control falls back under the Remote focus contract

#### Scenario: Required warnings and technical details
- **WHEN** setup, access, persistence, expiry or help presents explanatory content
- **THEN** it retains the applicable local-network, debugging, group-wide access, process-termination and global-policy warnings from the owning capability; internal protocol names, numeric identifiers and raw policy units are confined to Détails or explicitly labelled technical details rather than the primary explanation

### Requirement: Consistent Tsuyu brand identity
Tsuyu SHALL show its original mascot with a readable app name in a larger home signature and a compact header on secondary screens. The artwork SHALL retain its aspect ratio and colors. Brand decoration SHALL be non-interactive and SHALL NOT replace client identity, consent information or recovery actions.

#### Scenario: Home and secondary branding
- **WHEN** home or a secondary screen is shown
- **THEN** the shared mascot appears in the corresponding signature/header inside the safe area without stealing initial focus or obscuring the screen's main message

#### Scenario: Permission identity remains distinct
- **WHEN** an application requests access
- **THEN** the compact Tsuyu header identifies the manager separately from the requesting application's verified name and icon, including all members of a shared group

#### Scenario: Original artwork and constrained space
- **WHEN** the supplied brand export is placed or the available text space changes
- **THEN** only transparent outer padding can be removed from the art, it is not distorted or recolored, and the identity remains distinct without reducing essential copy below the text minimum

### Requirement: Return to the opening application
On Android 14+, when another installed app opens `MainActivity` in its own task and shares its identity through the platform launch identity, Tsuyu SHALL offer « Revenir à <label> » once the service is verified running and the persistence step has a final outcome. Activation SHALL finish Tsuyu so the caller is shown again. It SHALL NOT name a caller from intent extras or the referrer, and SHALL NOT return automatically. On Android 9–13 it SHALL omit this action and keep normal Back navigation.

#### Scenario: Return after verified setup
- **WHEN** on Android 14 or later SygixOs opens Tsuyu with a shared identity and startup then preparation complete
- **THEN** « Revenir à SygixOs » appears as the main action with focus, and activating it shows SygixOs again; SygixOs then observes the binder through `Shizuku.addBinderReceivedListenerSticky`

#### Scenario: Already running at entry
- **WHEN** on Android 14 or later the caller opens Tsuyu while the service is running and persistence has a final outcome
- **THEN** the return action is present at once and receives initial focus

#### Scenario: Pending or failed setup
- **WHEN** startup or preparation is pending, refused by the user or failed
- **THEN** no return action is shown; recovery keeps focus and Back still returns to the caller

#### Scenario: Identity not shared or caller missing
- **WHEN** the launch carries no shared identity, Tsuyu launched itself or the caller package is no longer installed
- **THEN** no return action exists and Back keeps its current behavior

#### Scenario: Recreation and sub-screens
- **WHEN** on Android 14 or later the activity is recreated or the user returns from a sub-screen or Android settings
- **THEN** the return action keeps its label and availability, and focus is restored to the initiating control when present, otherwise to the return action

#### Scenario: State after reboot
- **WHEN** the TV reboots while Tsuyu was opened by a caller
- **THEN** no return action persists; a new caller launch is required

#### Scenario: Return action disappears
- **WHEN** a state change removes the focused return action
- **THEN** focus moves to the current main action under the Remote focus contract

#### Scenario: Android 9 through Android 13
- **WHEN** a client opens Tsuyu in its task on Android 9–13 and setup finishes or the service is already running
- **THEN** no named or replacement completion action appears, focus follows the current main action and Back finishes home to reveal the previous activity; lifecycle refresh does not call unavailable launch-identity APIs

#### Scenario: Untrusted identity on an older platform
- **WHEN** an Android 9–13 launch supplies a package name through extras or a referrer
- **THEN** it cannot create a caller label or named return action, and Back retains normal task-stack behavior

#### Scenario: Startup deadline before caller return
- **WHEN** startup or preparation times out after a client launch
- **THEN** no completed-setup return action appears; the owning recovery action has focus and Back remains available without granting client access

### Requirement: Language selection across supported Android versions
Tsuyu SHALL offer system language plus English, French, German, Spanish and Italian from home on every supported Android version, including before setup. The selected language SHALL apply across all screens and survive process death and reboot. System mode SHALL resolve supported system languages with English fallback; changing language SHALL NOT change access or persistence settings.

#### Scenario: Language selected
- **WHEN** the user selects a supported language on Android 9 or later
- **THEN** the visible screen and subsequently opened home, permission, persistence and available update screens use it, with the selected language still focused after recreation

#### Scenario: System language or unsupported locale
- **WHEN** system mode is selected and the system locale changes or contains no supported language
- **THEN** Tsuyu follows the supported system language or falls back to English without persisting that fallback as an explicit language choice

#### Scenario: User leaves without a selection
- **WHEN** the user presses Back without selecting a different language
- **THEN** the current choice remains and home restores focus to its language entry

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
- **WHEN** the language screen opens or the user navigates its controls
- **THEN** the selected choice has initial focus, directions follow visible order without wrapping, Back returns to the initiating home entry, and a disappearing focused control falls back under the Remote focus contract

### Requirement: Quoted labels identify string resources
A label quoted in French in any requirement or scenario of any capability SHALL identify a string resource by its French value, not the displayed language. The screen SHALL show that resource in the language selected under "Language selection across supported Android versions".

#### Scenario: Quoted label in another language
- **WHEN** a scenario names a label by its French value, such as « Autoriser », and the selected language is English, German, Spanish or Italian
- **THEN** the control shows the same string resource in the selected language, and its position, focus order and effect are those the scenario describes

#### Scenario: Quoted label in French or system mode
- **WHEN** the selected language is French, or system mode resolves to French
- **THEN** the control shows the quoted text itself
