# Spec Delta

## MODIFIED Requirements

### Requirement: Release discovery
In standalone builds, Tsuyu SHALL obtain versions with one unauthenticated HTTPS request to the public releases of its repository, with bounded connect, read and total timeouts and no personal data, identifier, token or cookie. It SHALL offer the eligible release whose `versionCode`, computed with the build formula, is the highest and strictly greater than the installed one. Prereleases SHALL be offered only when « Inclure les préversions » is enabled, which is disabled by default.

#### Scenario: Newer release available
- **WHEN** a check succeeds and an eligible release has a greater `versionCode`
- **THEN** « Version X disponible » is stored and shown, with « Mettre à jour vers X »

#### Scenario: Up to date or ineligible releases
- **WHEN** no eligible release is newer, or a release is a draft or lacks an exact `vX.Y.Z` or `vX.Y.Z-(alpha|beta|rc).N` tag or a fully uploaded HTTPS standalone APK with published size and `sha256:` digest under the versioned name or the legacy `tsuyu.apk` name
- **THEN** « Tsuyu est à jour » is shown and ineligible releases are ignored without error

#### Scenario: Prerelease opt-in
- **WHEN** the newest eligible release is a prerelease and « Inclure les préversions » is off
- **THEN** it is not offered; turning the option on recomputes the offer from known releases without a new request

#### Scenario: Network unavailable or timeout
- **WHEN** the request cannot connect, times out or returns an unreadable answer
- **THEN** the check ends with a stored cause (« Réseau indisponible », « Délai dépassé », « Réponse illisible ») and a previously offered version stays offered

#### Scenario: Rate limit
- **WHEN** the API answers a check or the release read before a download with 429, or 403 with no remaining quota or with a `Retry-After` header
- **THEN** the published retry time, otherwise one hour later and never more than 24 hours later, is persisted and no automatic check or release read before an automatic download is sent before it, even after reboot; a manual check or update still sends its request, and a successful read clears the retry time

#### Scenario: Refusal that is not a rate limit
- **WHEN** the API answers 403 with quota remaining and no `Retry-After` header
- **THEN** the check ends as a network failure and stores no retry time

#### Scenario: State after reboot
- **WHEN** the TV reboots
- **THEN** the update screen shows the stored offer or last result without a new request until an automatic check is due

### Requirement: Update checks
In standalone builds, « Rechercher les mises à jour » SHALL always send a check. An automatic check SHALL run at most once per 24 hours, only with a validated network and after any stored retry time that still applies: when home opens while « Mises à jour automatiques » is off, and as a periodic background job while it is on. Automatic checks SHALL be silent and only change stored state shown on the update screen and home.

#### Scenario: Automatic check due
- **WHEN** home opens more than 24 hours after the last check with auto-update off
- **THEN** a background check runs without dialog or focus change

#### Scenario: Automatic check not due
- **WHEN** the last check is less than 24 hours old, or the retry time is in the future and at most 24 hours away
- **THEN** no automatic check is sent; in the retry-time case, the release read before an automatic download is not sent either

#### Scenario: Automatic check fails
- **WHEN** an automatic check fails
- **THEN** no message interrupts the user; the cause and time are stored and shown on the update screen, a known offer stays visible, and the automatic run sends no further request

#### Scenario: Background job after reboot
- **WHEN** the TV reboots with auto-update on
- **THEN** the periodic check stays scheduled and respects the 24-hour and retry-time rules
