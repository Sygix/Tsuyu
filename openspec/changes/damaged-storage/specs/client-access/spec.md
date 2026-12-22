# client-access Delta

## ADDED Requirements

### Requirement: Damaged authorization storage
When the authorization file cannot be decoded, Tsuyu SHALL restart that file from empty and the server SHALL start with no recorded decision. An empty file SHALL NOT grant access to any app. Automatic startup, added catalogs, language and update settings SHALL be kept.

#### Scenario: Server starts with a damaged file
- **WHEN** the server starts and the authorization file is damaged
- **THEN** it becomes ready, and for an app that was authorized before, `checkSelfPermission()` returns PERMISSION_DENIED and privileged calls are refused

#### Scenario: App asks again
- **WHEN** an app authorized or refused before the reset calls `Shizuku.requestPermission(requestCode)`
- **THEN** the confirmation screen opens, and access is granted only if the user authorizes it
