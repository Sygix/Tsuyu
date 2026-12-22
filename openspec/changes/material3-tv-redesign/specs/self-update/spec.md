## MODIFIED Requirements

### Requirement: Update screen navigation
In standalone builds, Home and « Paramètres » SHALL offer a « Mises à jour » tile. The update screen SHALL show the installed version, status, progress, last result with its failure reason even with an offer, « Dernière vérification » and a non-focusable « Notes de version » QR code, then an action grid: « Mettre à jour vers X » when offered, « Rechercher les mises à jour », « Mises à jour automatiques » and « Inclure les préversions ». It SHALL follow the Remote focus contract.

#### Scenario: Initial focus
- **WHEN** the screen opens
- **THEN** « Mettre à jour vers X » holds focus when present, otherwise « Rechercher les mises à jour »

#### Scenario: Edges and Back
- **WHEN** the user presses a direction at the grid edges or Back
- **THEN** focus does not wrap, Left at the content edge enters the rail, and Back returns to the opener, Home or « Paramètres », with its « Mises à jour » tile focused

#### Scenario: Release notes and last check
- **WHEN** the screen opens after at least one completed check
- **THEN** the QR code encodes the release-notes page of the offered version, or of the installed version when none is offered, and « Dernière vérification » shows the date and time of the last completed check; neither takes focus

#### Scenario: Failed attempt while a version is offered
- **WHEN** the last check, download or installation failed, for example because the connection was cut or GitHub asked to wait, and a version is still offered
- **THEN** the offer and « Mettre à jour vers X » stay as they are, and one separate line, not focusable, says why in everyday words and when to try again: now, or later if GitHub asked to wait; only its icon uses the error role

#### Scenario: Failure reason disappears
- **WHEN** a new check or update starts, or a later one succeeds
- **THEN** the previous reason is no longer shown; a new failure shows its own reason

#### Scenario: Toggles and running operation
- **WHEN** the user activates a toggle tile or a check/download is running
- **THEN** the tile keeps focus with its new state as text; during work, unavailable tiles are not focusable and Back stays available

#### Scenario: Return from preparation
- **WHEN** the user returns from the persistence explanation or Android settings
- **THEN** focus returns to the initiating action when present, otherwise to the current main action

#### Scenario: Focused action disappears
- **WHEN** an offer disappears, or a check or an update starts while the focused action becomes unavailable
- **THEN** focus moves to « Rechercher les mises à jour » when it is available, otherwise to the first available tile, otherwise to the active rail entry under the Remote focus contract

#### Scenario: State after reboot
- **WHEN** the screen opens after a TV reboot
- **THEN** the tile and screen show the stored last result, the screen also shows its failure reason if any and « Dernière vérification », and no download in progress is claimed
