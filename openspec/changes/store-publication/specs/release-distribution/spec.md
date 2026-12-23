## ADDED Requirements

### Requirement: Store-delivered runtime equivalence
The store-delivered installation SHALL preserve the supported Android baseline, all five selectable languages and the existing service/client contracts, including from split APK delivery. Publication readiness SHALL be verified against the delivered format and applicable ABI/page-size requirements rather than inferred solely from a universal APK build. A store-initiated update SHALL apply no idle gate; the service SHALL resume by itself only when `boot-persistence` is ready.

#### Scenario: Play-delivered startup
- **WHEN** a device installs the store build from a Play testing track
- **THEN** the packaged server starts from the installed application and an authorized client can use binder delivery, remote processes and UserServices under shizuku-api

#### Scenario: Language selection after split delivery
- **WHEN** the user chooses any supported language without downloading another language package
- **THEN** the existing cross-version language contract works for all screens

#### Scenario: Permission refused
- **WHEN** the user refuses debugging or a client permission on a store-delivered installation
- **THEN** the corresponding local-start or client-access refusal contract applies unchanged

#### Scenario: Missing packaged facility or incompatible ABI
- **WHEN** a delivered artifact lacks a required server class, resource or usable architecture
- **THEN** that artifact fails runtime acceptance and the affected devices are not claimed as supported

#### Scenario: Delivered startup timeout
- **WHEN** server or client startup reaches its deadline after store installation
- **THEN** existing recovery behavior is shown and delivery is not marked validated without resolving or documenting the failure

#### Scenario: Delivered upgrade and reboot
- **WHEN** the store replaces a configured installation and the device subsequently reboots
- **THEN** startup uses the current installed package, its retained key and matching client decisions under boot-persistence

#### Scenario: Store update without persistence prepared
- **WHEN** the store replaces a running installation whose automatic startup is not enabled or was disabled
- **THEN** the old server exits, attached clients observe `binderDied` and receive no new binder, and the next home shows the service stopped with its start action focused and no update-success message

#### Scenario: Store update while a client is busy
- **WHEN** the store replaces the package while a client holds a remote process or a UserService
- **THEN** that process and that UserService end with the manager package lifecycle and the client observes `binderDied`; it receives a new binder through Shizuku.addBinderReceivedListenerSticky after the restart only when `boot-persistence` is ready

### Requirement: Developer-signed F-Droid delivery
F-Droid publication SHALL use a reproducible store APK with the developer's expected release certificate. The source recipe SHALL identify the source revision and reference binary, and SHALL take the version of each release from the committed version file at its stable tag. A failed reproducibility or certificate check SHALL block that version's F-Droid publication rather than silently switching signing identity.

#### Scenario: Matching rebuild
- **WHEN** the independent recipe reproduces the release APK and its signature verifies against the allowed developer certificate
- **THEN** the matching developer-signed store APK is eligible for F-Droid publication

#### Scenario: Rebuild mismatch
- **WHEN** rebuilt contents or the reference certificate differ
- **THEN** the mismatch is diagnosed and the version remains unpublished through that recipe

#### Scenario: New stable tag detected
- **WHEN** a stable tag is published whose version file records a higher versionCode
- **THEN** the recipe's update check reports that versionName and versionCode from the file, without a manual recipe edit and without a version variable

#### Scenario: Compatible F-Droid upgrade
- **WHEN** a newer F-Droid-delivered store APK replaces a compatible standalone installation
- **THEN** the channel-migration contract applies without uninstalling or resetting its private data

### Requirement: Store publication readiness
Each store submission SHALL include accurate TV listing assets, privacy information, required declarations and reviewer setup instructions. The README SHALL carry an « Availability » table with one row per channel (GitHub releases, Google Play, F-Droid) giving one status among prepared, testing, submitted, live and blocked, with the next action for a blocked or submitted row. Device-specific support SHALL follow device-validation evidence and store-delivered runtime acceptance.

#### Scenario: Play signing and testing
- **WHEN** the Play channel is prepared for publication
- **THEN** its delivered signing identity is checked for compatible upgrades and applicable account testing, TV-quality and permission declarations are completed before production rollout

#### Scenario: Store review requires action
- **WHEN** a store rejects, delays or requests information about a submission
- **THEN** that channel's row in the README « Availability » table shows submitted or blocked with the next action, and no document or listing presents it as live

#### Scenario: Channel becomes available
- **WHEN** an installation from the store listing has been verified on a device
- **THEN** that channel's row shows live with the listing link

#### Scenario: Account or publication inputs missing
- **WHEN** account verification, a privacy URL, required declarations or applicable testing cannot be completed
- **THEN** the affected row shows blocked with its missing input while independently ready channels can proceed
