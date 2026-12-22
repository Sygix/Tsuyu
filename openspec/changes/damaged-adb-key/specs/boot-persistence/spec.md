# boot-persistence Delta

## ADDED Requirements

### Requirement: Background work with a replaced key
When a background task finds a damaged key, Tsuyu SHALL replace it as defined in `local-start` and report that authorization is required if the new key is not accepted. Once a system prompt was refused or not answered, an automatic restart SHALL NOT open another one for the same boot or update event. The periodic authorization refresh SHALL open none. Later attempts SHALL reuse the new key.

#### Scenario: Nobody answers after a boot or an update
- **WHEN** an automatic restart replaces a damaged key and the system prompt is refused or not answered within its deadline
- **THEN** the restart ends as authorization required, is not retried for that event, and Home offers the recovery

#### Scenario: Refresh finds a damaged key
- **WHEN** the periodic refresh replaces a damaged key while adb is reachable
- **THEN** no system prompt opens, the running service is not stopped, and the authorization warning offers the renewal, which uses the same new key
