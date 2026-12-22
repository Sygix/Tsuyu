## MODIFIED Requirements

### Requirement: Current installed client diagnostics
Each access group's detail page in « Applications » SHALL show a « Connexion » card. With a verified service, « Applications » SHALL list every detected current-user app requesting the upstream API permission; apps without a consent record SHALL appear under « Autres ». The card SHALL show delivery, attachment and consent as separate steps, attributing attachment to an app only with verified package evidence. Missing evidence SHALL NOT imply success, incompatibility or refusal.

#### Scenario: Newly installed and undecided client
- **WHEN** a detected app is installed and has never contacted Tsuyu or requested consent
- **THEN** it appears under « Autres » with no confirmed attachment and no decision; its « Connexion » card suggests opening the app and using its relevant feature, without calling `requestPermission` on the app's behalf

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
- **THEN** the card reports refusal separately from connection status, shows a live attachment as « L'application a contacté Tsuyu » in neutral colours so that nothing reads as granted, leaves out the delivery step that this attachment implies, and the same detail page offers « Permettre une nouvelle demande » under `client-access`, where only explicit reset allows another request

#### Scenario: Provider, observer or package unavailable
- **WHEN** an app has a missing provider, a delivery failure is reported, the observation facility is unavailable or the app is uninstalled
- **THEN** the card distinguishes a known delivery failure, marked only on the failing step, from unavailable evidence, and stale identities are dropped; it offers « Actualiser l'état » or reopening the app, without claiming an unsupported cause

#### Scenario: Discovery or snapshot times out
- **WHEN** the running server cannot complete a current snapshot within its deadline
- **THEN** the list or card shows an actionable unavailable state with retry, without representing stale data as live or an unknown result as an empty list

#### Scenario: Stopped service or reboot
- **WHEN** the service is stopped, dies, or the TV reboots
- **THEN** old live evidence is discarded; while the service is unavailable « Applications » explains that it cannot check apps under `client-access`, and a new service reports only its own live observations and matching current consent

### Requirement: Read-only diagnostic navigation
Diagnosis SHALL use manager-only local evidence without writing to the consent store, triggering delivery or sending data off the TV. Opening a detail page SHALL NOT start a new scan of installed apps. Navigation of the list, detail pages and recovery links SHALL follow "Authorized apps and effective revocation" in `client-access`, with « Actualiser l'état » refreshing the snapshot.

#### Scenario: Consent belongs to an old identity
- **WHEN** the user opens or refreshes a detail page after an identity change and a stored decision only matches the previous identity
- **THEN** the current app is reported as undecided if its identity is verified, or unverified if it cannot be resolved; diagnostics leaves the stored decision untouched

#### Scenario: List, detail and return
- **WHEN** the user opens « Applications », selects a group or returns from another screen
- **THEN** focus, edges and Back follow `client-access`; opening several detail pages in a row shows the same observations until « Actualiser l'état » or a live-state change refreshes them

#### Scenario: Focused evidence disappears
- **WHEN** a focused app is removed or its recovery action is no longer available
- **THEN** focus falls back as `client-access` defines, and returning later does not reopen a removed app's details

#### Scenario: User declines a recovery action
- **WHEN** the user presses Back from a detail page or leaves a recovery flow without a decision
- **THEN** viewing diagnostics has not changed app access or service policy
