# client-connection-diagnostics Specification

## Purpose

Explain which installed Shizuku API clients Tsuyu detects, why their connection or access may be unavailable, and what the user can do next from the TV.

## Requirements

### Requirement: Current installed client diagnostics
Home SHALL offer diagnostics even while Tsuyu is stopped. With a verified service, the screen SHALL list all detected current-user apps requesting the upstream API permission, including apps without a consent record. It SHALL show delivery, attachment and effective consent separately. Attachment SHALL be attributed to an app only with verified package evidence; otherwise it SHALL be shown at verified group level. Missing evidence SHALL NOT imply success, incompatibility or refusal.

#### Scenario: Newly installed and undecided client
- **WHEN** a detected app is installed and has never contacted Tsuyu or requested consent
- **THEN** it appears with no confirmed attachment and no decision; the explanation suggests opening the app and using its relevant feature, without calling `requestPermission` on the app's behalf

#### Scenario: Delivery without attachment
- **WHEN** `sendBinder` completes for an app but it has not completed `attachApplication`
- **THEN** Tsuyu shows provider delivery observed and no confirmed live attachment; it does not claim the client has a usable binder, is authorized, or has working features

#### Scenario: Attached client
- **WHEN** the installed app finishes authenticated `attachApplication` with a live callback and Tsuyu can verify the specific installed package
- **THEN** its current attachment is shown separately from access; the attached client can observe a live binder and its own `checkSelfPermission()` outcome, which may still be denial

#### Scenario: Shared UID lacks per-app evidence
- **WHEN** two installed candidates share a verified UID group and only one live attachment is observed without independent evidence identifying its package
- **THEN** diagnostics shows the group connection as such and does not mark either app individually attached, even if the attachment named one package

#### Scenario: Existing explicit refusal
- **WHEN** a detected app's group is refused
- **THEN** the screen reports refusal separately from connection status and offers to open existing access management, where only explicit reset allows another request

#### Scenario: Provider, observer or package unavailable
- **WHEN** an app has a missing provider, a delivery failure is reported, the observation facility is unavailable or the app is uninstalled
- **THEN** Tsuyu distinguishes a known delivery failure from unavailable evidence and drops stale identities; it offers a meaningful action such as reopening the app or refreshing, without claiming an unsupported cause

#### Scenario: Discovery or snapshot times out
- **WHEN** the running server cannot complete a current snapshot within its deadline
- **THEN** the screen shows an actionable unavailable state and offers refresh without representing stale data as live or an unknown result as an empty list

#### Scenario: Stopped service or reboot
- **WHEN** the service is stopped, dies, or the TV reboots
- **THEN** old live evidence is discarded; when the service is unavailable the diagnostic screen explains that it cannot inspect clients and offers the Home start flow, and a new service reports only its own live observations and matching current consent

### Requirement: Read-only diagnostic navigation
Diagnosis SHALL use manager-only local evidence without writing to the consent store, triggering delivery or sending data off the TV. The diagnostic list, app details and recovery links SHALL use the `tv-navigation` focus contract with explicit refresh and Back.

#### Scenario: Consent belongs to an old identity
- **WHEN** the user opens or refreshes diagnostics after an identity change and a stored decision only matches the previous identity
- **THEN** the current app is reported as undecided if its identity is verified, or unverified if it cannot be resolved; diagnostics leaves the stored decision untouched

#### Scenario: List, detail and return
- **WHEN** the user opens diagnostics, selects an app or returns from another screen
- **THEN** the first app is initially focused when present, otherwise the available recovery or refresh action is focused; detail focuses its applicable recovery or return action; directions follow visible order without wrapping; Back restores the initiating row or Home entry

#### Scenario: Focused evidence disappears
- **WHEN** a focused app is removed or its recovery action is no longer available
- **THEN** focus falls back to the next app, previous app or applicable recovery/return action in that order; returning later does not reopen a removed app's details

#### Scenario: User declines a recovery action
- **WHEN** the user presses Back from diagnostics or leaves a recovery flow without a decision
- **THEN** viewing diagnostics has not changed app access or service policy
