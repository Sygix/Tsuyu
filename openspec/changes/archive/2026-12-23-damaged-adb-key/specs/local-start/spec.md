# local-start Delta

## ADDED Requirements

### Requirement: Damaged private key
When the stored private key is empty, larger than 4096 bytes, not decodable as an RSA key or does not match public exponent 65537, Tsuyu SHALL replace it with a new one, saved before use. The new key SHALL give no access until the user accepts the system prompt. When the key cannot be read or checked for any other reason, Tsuyu SHALL keep the file and report a key error with a retry. Other stored data SHALL be kept.

#### Scenario: Start with a damaged key
- **WHEN** the user starts Tsuyu with a damaged key and accepts “Always allow” on the system prompt
- **THEN** the service starts, and later starts reuse the new key without another prompt

#### Scenario: User refuses the new key
- **WHEN** the user refuses or ignores the system prompt for the new key
- **THEN** the service does not start, and a retry asks again with the same new key

#### Scenario: Key temporarily unreadable
- **WHEN** reading the key fails with an I/O error or no RSA provider is available
- **THEN** the file is unchanged, the key error offers a retry without asking for a reinstall, and a later start that can read the key needs no new authorization

#### Scenario: New key cannot be saved
- **WHEN** the key is damaged and the new one cannot be written
- **THEN** the key error is shown and no system prompt opens

#### Scenario: Loading times out
- **WHEN** creating the new key exceeds the loading deadline
- **THEN** the start reports a timeout, and all later attempts use one single saved key

#### Scenario: Reboot after the replacement
- **WHEN** the TV reboots after the new key was authorized
- **THEN** Tsuyu reuses it without a new authorization
