## MODIFIED Requirements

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

#### Scenario: Reopened right after a GitHub limit
- **WHEN** GitHub asked to wait less than an hour ago for a source without a local list, and the user reopens « Découvrir »
- **THEN** no new request leaves for that source and its actionable unavailable state stays shown; « Réessayer » and « Actualiser » still make a request

### Requirement: External official pages and remote navigation
Each entry SHALL identify the app, what it does and the destination domain. Its primary category SHALL appear in the list and details using the current app language. Tsuyu SHALL offer separate actions to open the official HTTPS page and show its QR code, including when a TV handler is available. It SHALL neither download an APK nor install an app or authorize access. Screen actions SHALL follow `tv-navigation`.

#### Scenario: Open a destination
- **WHEN** the user selects an app and chooses « Ouvrir la page officielle »
- **THEN** a platform handler receives the validated HTTPS destination; the community source and destination are visible before activation, and no Tsuyu consent action is taken

#### Scenario: Source or destination not shown yet
- **WHEN** the user chooses « Ouvrir la page officielle » before the source and domain of the current destination were shown, including after the destination changed
- **THEN** nothing opens and focus moves to them; once each part of them was visible, at once or by scrolling when they are taller than the visible area, the action opens the page

#### Scenario: User prefers the QR code
- **WHEN** the TV has a suitable HTTPS handler and the user chooses « Afficher le QR code »
- **THEN** Tsuyu displays the same destination as a QR code with a readable domain, launches no external app, and Back restores focus to « Afficher le QR code »

#### Scenario: External handler missing or unavailable
- **WHEN** the TV has no suitable handler or external opening fails
- **THEN** Tsuyu stays on the entry, marks only the failing line in the error colour and focuses the QR action for the same destination; rendering or opening failure has actionable feedback

#### Scenario: User returns without opening
- **WHEN** the user presses Back instead of opening a link, or leaves the QR view
- **THEN** no external navigation is initiated and focus returns to the initiating entry or action

#### Scenario: List, sources and disappearing focus
- **WHEN** « Découvrir » opens, the user navigates at an edge, an entry disappears on refresh, or the user returns from « Gérer les sources » or an external app
- **THEN** the first entry is initially focused, otherwise « Réessayer » when the list is empty or unavailable, otherwise « Gérer les sources »; details focus « Ouvrir la page officielle »; « Gérer les sources » focuses its first non-destructive action and refreshes each source; movement follows visible order without wrapping, Left at the content edge enters the rail, and Back returns to the opener with the initiating control focused, or the next entry, previous entry or current main action in that order

#### Scenario: Retry on an empty or unavailable list
- **WHEN** « Découvrir » shows no entry because every source is empty, unavailable or timed out
- **THEN** the screen states which case applies and offers « Réessayer », which makes the bounded refresh of the owning requirement, alongside « Gérer les sources »

#### Scenario: Summaries in the feed language
- **WHEN** an entry's summary is shown in any app language
- **THEN** it is displayed as published in the feed, while its category, source and action labels use the app language

## ADDED Requirements

### Requirement: Category filter chips
« Découvrir » SHALL show filter chips « Toutes », « Personnalisation » and « Outils », each with its entry count, above the list. Selecting a chip SHALL show only entries of that existing primary category, without refetching or changing sources. « Toutes » SHALL be selected when the screen opens. Filtering is new navigation over the existing category field.

#### Scenario: Choose a filter
- **WHEN** focus is on « Outils » and the user presses center
- **THEN** the chip is marked selected, only `tools` entries remain listed in their existing order and the counts stay unchanged

#### Scenario: Chip navigation
- **WHEN** the user moves up from the first entry or moves along the chips
- **THEN** focus reaches the chips, left/right moves between them and « Gérer les sources » without wrapping, down returns to the first listed entry, and Left at the first chip enters the rail

#### Scenario: Empty category or failed refresh
- **WHEN** a selected category has no entry, or a refresh fails while a filter is selected
- **THEN** the list states that the category is empty or shows the last valid list under the same filter with the unavailable status in the sun role, and focus stays on the selected chip

#### Scenario: Filter after return or reboot
- **WHEN** the user returns from an entry's details, or reopens « Découvrir » after leaving it or after a TV reboot
- **THEN** returning from details keeps the selected chip and restores focus to the entry; reopening selects « Toutes »
