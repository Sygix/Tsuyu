## MODIFIED Requirements

### Requirement: Store home navigation
Store builds SHALL omit the « Mises à jour » tile from Home and « Paramètres », and update-specific notices, while preserving the remaining order and the Remote focus contract. Removal of update UI SHALL NOT remove « Applications », « Langue », « Au démarrage » with every control `boot-persistence` defines for it, or the platform-appropriate caller-return behavior. A store build SHALL add no updater action to any screen.

#### Scenario: Initial focus and navigation
- **WHEN** store Home or « Paramètres » opens and the user navigates
- **THEN** the main action receives initial focus, D-pad follows visible order without wrapping and no hidden update tile receives focus

#### Scenario: Return from a sub-screen
- **WHEN** the user returns from « Applications », « Langue », « Au démarrage » or system settings
- **THEN** the opener appears with the initiating control focused when present, otherwise its current main action; Back on Home exits normally

#### Scenario: Restored update focus disappears
- **WHEN** activity state from a standalone installation refers to an update control after migration to store
- **THEN** focus falls back to the current main action and no removed updater screen is opened

#### Scenario: Persistence controls on a store build
- **WHEN** automatic startup is enabled on a store build and the user opens « Au démarrage »
- **THEN** « Désactiver » is offered, « Renouveler l'autorisation » is offered and initially focused under the conditions `boot-persistence` sets for it, both behave as on a standalone build and no updater action is shown
