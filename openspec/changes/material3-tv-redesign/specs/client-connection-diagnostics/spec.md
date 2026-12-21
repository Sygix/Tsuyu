## MODIFIED Requirements

### Requirement: Current installed client diagnostics
Each app's detail page in « Applications » SHALL show a « Connexion » card, even while Tsuyu is stopped. With a verified service, « Applications » SHALL list all detected current-user apps requesting the upstream API permission, including those without a consent record. The card SHALL show delivery, attachment and consent as separate steps, attributing attachment to an app only with verified package evidence. Missing evidence SHALL NOT imply success, incompatibility or refusal.

#### Scenario: Newly installed and undecided client
- **WHEN** a detected app is installed and has never contacted Tsuyu or requested consent
- **THEN** it appears in « Applications » with no confirmed attachment and no decision; its « Connexion » card suggests opening the app and using its relevant feature, without calling `requestPermission` on the app's behalf

#### Scenario: Delivery without attachment
- **WHEN** `sendBinder` completes for an app but it has not completed `attachApplication`
- **THEN** the card shows « Pas encore connectée » with delivery observed and no confirmed live attachment; it does not claim the client has a usable binder, is authorized, or has working features

#### Scenario: Attached client
- **WHEN** the installed app finishes authenticated `attachApplication` with a live callback and Tsuyu can verify the specific installed package
- **THEN** the card shows its current attachment separately from access; the attached client can observe a live binder and its own `checkSelfPermission()` outcome, which may still be denial

#### Scenario: Shared UID lacks per-app evidence
- **WHEN** two installed candidates share a verified UID group and only one live attachment is observed without independent evidence identifying its package
- **THEN** the card states that one app of the group is connected without naming it, and does not mark either app individually attached, even if the attachment named one package

#### Scenario: Existing explicit refusal
- **WHEN** a detected app's group is refused
- **THEN** the card reports refusal separately from connection status, and the same detail page offers « Autoriser à nouveau » under `client-access`, where only explicit reset allows another request

#### Scenario: Provider, observer or package unavailable
- **WHEN** an app has a missing provider, a delivery failure is reported, the observation facility is unavailable or the app is uninstalled
- **THEN** the card distinguishes a known delivery failure, marked only on the failing step, from unavailable evidence, and stale identities are dropped; it offers « Actualiser l'état » or reopening the app, without claiming an unsupported cause

#### Scenario: Discovery or snapshot times out
- **WHEN** the running server cannot complete a current snapshot within its deadline
- **THEN** the list or card shows an actionable unavailable state with retry, without representing stale data as live or an unknown result as an empty list

#### Scenario: Stopped service or reboot
- **WHEN** the service is stopped, dies, or the TV reboots
- **THEN** old live evidence is discarded; while the service is unavailable « Applications » explains that it cannot check apps and offers « Aller au démarrage du service », which opens Home with its start action focused, and a new service reports only its own live observations and matching current consent

### Requirement: Read-only diagnostic navigation
Diagnosis SHALL use manager-only local evidence without writing to the consent store, triggering delivery or sending data off the TV. The « Applications » list, the detail page with its « Connexion » card and recovery links SHALL use the `tv-navigation` focus contract with « Actualiser l'état » and Back.

#### Scenario: Consent belongs to an old identity
- **WHEN** the user opens or refreshes a detail page after an identity change and a stored decision only matches the previous identity
- **THEN** the current app is reported as undecided if its identity is verified, or unverified if it cannot be resolved; diagnostics leaves the stored decision untouched

#### Scenario: List, detail and return
- **WHEN** the user opens « Applications », selects an app or returns from another screen
- **THEN** the first app is initially focused when present, otherwise the available recovery action, otherwise the active rail entry; the detail page focuses its applicable recovery action or « Actualiser l'état »; directions follow visible order without wrapping; Back restores the initiating row or Home block

#### Scenario: Focused evidence disappears
- **WHEN** a focused app is removed or its recovery action is no longer available
- **THEN** focus falls back to the next app, previous app or applicable recovery action in that order, otherwise to the active rail entry; returning later does not reopen a removed app's details

#### Scenario: User declines a recovery action
- **WHEN** the user presses Back from a detail page or leaves a recovery flow without a decision
- **THEN** viewing diagnostics has not changed app access or service policy
