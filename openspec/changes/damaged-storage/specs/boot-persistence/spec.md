# boot-persistence Delta

## ADDED Requirements

### Requirement: Damaged automatic-startup storage
When the automatic-startup file cannot be decoded, Tsuyu SHALL restart that file from empty and treat automatic startup as not configured. It SHALL NOT start the service automatically until the user enables automatic startup again. Authorizations, added catalogs, language and update settings SHALL be kept.

#### Scenario: Damaged file at boot
- **WHEN** the TV boots or Tsuyu is updated and the automatic-startup file is damaged
- **THEN** the service is not started automatically, even if automatic startup was on or a manual stop was saved

#### Scenario: User sets up again
- **WHEN** the user opens Tsuyu after the reset and completes the setup
- **THEN** automatic startup is saved and works at the next boot
