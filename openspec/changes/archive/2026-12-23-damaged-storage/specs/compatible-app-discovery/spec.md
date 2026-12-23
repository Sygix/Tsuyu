# compatible-app-discovery Delta

## ADDED Requirements

### Requirement: Damaged catalog storage
When the catalog file cannot be decoded, Tsuyu SHALL restart that file from empty, keep the official source and load its list again. Automatic startup, authorizations, language and update settings SHALL be kept.

#### Scenario: Discover opens with a damaged file
- **WHEN** the user opens Discover and the catalog file is damaged
- **THEN** only the official source is present, its list is fetched again, and the user can add the other sources again
