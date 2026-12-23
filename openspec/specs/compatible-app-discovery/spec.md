# compatible-app-discovery Specification

## Purpose

Help TV users find apps that use Tsuyu or the Shizuku API and work with a TV remote, through independently maintained lists and links to the apps' official pages.

## Requirements

### Requirement: Official and user-added discovery sources
Tsuyu SHALL offer a discovery screen from Home in both builds independently of service state. A dedicated public GitHub repository SHALL provide the official list. Users SHALL be able to explicitly add and remove other public GitHub repositories with the same format. Every entry SHALL identify its source and include one supported primary category (`tools` or `personalization`). Third-party claims SHALL be distinguished from Tsuyu's official list.

#### Scenario: Official list and criteria
- **WHEN** the user opens the discovery screen
- **THEN** the built-in official source is available without user configuration; its published entries describe what each TV-usable app does, give it one primary category and link to an official destination, with documented verification against Tsuyu on an Android TV device or emulator before inclusion

#### Scenario: Add and remove a community repository
- **WHEN** the user confirms a new public repository that publishes a valid list or explicitly removes a configured community source
- **THEN** the accepted source and its entries become available, or its entries and local copy disappear respectively, without changing the official source or other repositories

#### Scenario: User cancels source input
- **WHEN** the user pastes or types a repository and cancels or backs out before confirmation
- **THEN** no source is added and the proposed repository is not contacted

#### Scenario: Invalid, private or unavailable repository
- **WHEN** an input is invalid, needs credentials, has no valid list, or the initial fetch fails or times out
- **THEN** Tsuyu explains the problem and offers correction or retry; it never asks for GitHub credentials or changes working sources

#### Scenario: Source state survives reboot
- **WHEN** the TV reboots or Tsuyu is updated
- **THEN** accepted sources and their last valid lists remain available, and removed sources stay removed

### Requirement: Offline list and bounded refresh
Tsuyu SHALL retain each source's last valid list and allow explicit refresh. It SHALL make a bounded attempt to load sources without a local list when discovery is opened. Retrieval SHALL use ordinary manager-side HTTPS, independently per source, with validation before replacement. Browsing or refresh SHALL NOT send the device's installed packages or permission decisions to any source.

#### Scenario: Successful refresh
- **WHEN** a configured repository publishes a valid replacement and the user refreshes
- **THEN** that source's entries and update status change together and another source's entries cannot be overwritten by it

#### Scenario: No network, malformed update or timeout
- **WHEN** the network is unavailable, the endpoint fails, returns invalid content or exceeds the deadline
- **THEN** a previously valid list remains readable with its last successful refresh and unavailable status, while a source without cached data shows an actionable unavailable state; working sources remain usable

#### Scenario: An entry omits its category or uses an unsupported one
- **WHEN** a fetched list includes an entry with no supported primary category
- **THEN** Tsuyu rejects the list as invalid and does not replace any saved copy

#### Scenario: Empty or offline after reboot
- **WHEN** a repository validly lists no apps, or the TV is reopened offline after a reboot
- **THEN** a successful empty list is distinguishable from unavailable data; only the last valid cached data is shown where available

### Requirement: External official pages and remote navigation
Each entry SHALL identify the app, what it does and the destination domain. Its primary category SHALL appear in the list and details using the current app language. Tsuyu SHALL offer separate actions to open the official HTTPS page and show its QR code, including when a TV handler is available. It SHALL neither download an APK nor install an app or authorize access. Screen actions SHALL follow `tv-navigation`.

#### Scenario: Open a destination
- **WHEN** the user selects an app and chooses to open its official page
- **THEN** a platform handler receives the validated HTTPS destination; the community source and destination are visible before activation, and no Tsuyu consent action is taken

#### Scenario: User prefers the QR code
- **WHEN** the TV has a suitable HTTPS handler and the user chooses « Afficher le QR code »
- **THEN** Tsuyu displays the same destination as a QR code with a readable domain, launches no external app, and Back restores focus to « Afficher le QR code »

#### Scenario: External handler missing or unavailable
- **WHEN** the TV has no suitable handler or external opening fails
- **THEN** Tsuyu stays on the entry and focuses the QR action for the same destination; rendering or opening failure has actionable feedback

#### Scenario: User returns without opening
- **WHEN** the user presses Back instead of opening a link, or leaves the QR view
- **THEN** no external navigation is initiated and focus returns to the initiating entry or action

#### Scenario: List, sources and disappearing focus
- **WHEN** discovery opens, the user navigates at an edge, an entry disappears on refresh, or the user returns from a source screen or external app
- **THEN** the first entry or refresh action is initially focused, details focus the link or QR action, and source management focuses its first action; movement follows visible order without wrapping and return restores the initiating action or the next entry, previous entry or current main action in that order

### Requirement: Damaged catalog storage
When the catalog file cannot be decoded, Tsuyu SHALL restart that file from empty, keep the official source and load its list again. Automatic startup, authorizations, language and update settings SHALL be kept.

#### Scenario: Discover opens with a damaged file
- **WHEN** the user opens Discover and the catalog file is damaged
- **THEN** only the official source is present, its list is fetched again, and the user can add the other sources again
