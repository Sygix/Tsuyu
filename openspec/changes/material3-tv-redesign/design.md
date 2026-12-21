# Design

## Context

See proposal.md for motivation. Baseline: main at `12c2bc1` (v0.8.0), with the four open changes partly implemented.

Observed implementation:

- **One activity per screen family:** `MainActivity` (Home and guided setup through `ui/HomeScreen.kt` and `HomeViewModel`), `AccessActivity` (consent and the access list), `PersistenceActivity`, `DiagnosticsActivity`, `DiscoveryActivity` and `LanguageActivity`. Home opens each one; there is no shared navigation chrome.
- **Theme:** `ui/theme/TsuyuTheme.kt` and `Components.kt` hold the previous palette (`#A8D5FF` on `#10161E`), the system font, a 1.03 focus scale and the components from `material3-tv-alignment`.
- **Home:** `HomeViewModel` derives one main action plus an ordered action column (`restore(wanted, controls)` restores focus by control id). The persistence status, caller return and update notice are already presentation fields.
- **Discovery:** entries carry a `CatalogCategory` (`TOOLS`, `PERSONALIZATION`) shown as a label; there is no filter. The official list's refresh sits on the main list.
- **Strings:** `values*/strings.xml`, `diagnostics.xml` and `discovery.xml` in five languages.

The mockup « Tsuyu · Material 3 TV » defines tokens on page 00 (colour families, gradients, Figtree ramp, 1920 × 1080 canvas with a 96 × 54 safe area and an 8 px grid, radii, Expressive shapes, focus, mascot, icons) and components on page 01 (Tile, App card, App row, Mascot badge, Rail item, Rail, Hint key, Hint, Hint bar, Icon button, Section title, Filter chip, Status hero, Discover banner, Action button, Connection step). The action grid and the new hero button are being added to it.

## Goals / Non-Goals

**Goals:**
- One theme and one component set that mirror the Penpot tokens and components, so a board can be checked against code element by element.
- A shared section scaffold (rail, content, hint bar) used by every screen except Home.
- Migration screen family by screen family, each step shipping a working app with all existing behavior.

**Non-Goals:**
- No change to ViewModel domain state, operations, deadlines, the server, AIDL or storage.
- No single-activity rewrite or navigation library: the existing activities and their intents (consent over the caller, Android settings returns) keep working.
- No dynamic colour, light theme or font download.

## Decisions

### 1. Tokens as code, named after the mockup

- `ui/theme` gets `TsuyuColors` with one entry per DS.1 role (`primary`, `onPrimary`, `primaryContainer`, `onPrimaryContainer`, and the same for lilac, mint, peach, sun, night and error, plus `background`, `surface`, `surfaceHigh`, `surfaceHighest`, `scrim`, `text`, `muted`, `focus`). DS.2 gradients become `TsuyuGradients` built from those roles.
- A `SectionTone` enum (`Sun`, `Primary`, `Mint`, `Lilac`, `Night`, `Neutral`, `Error`) selects the container, content and gradient for tiles and headers. « Au démarrage » = `Sun`, « Mises à jour » = `Primary`, « Langue » = `Mint`, « Pause » = `Lilac`, paused state = `Night`, « Détails » = `Neutral`.
- `Error` is never a card tone: components accept it only for an icon, a status line or a badge. Text on `errorContainer` uses `onErrorContainer` (`#FFDAD6`), enforced by the component API rather than by each screen.
- `TsuyuType` defines the nine DS.3 roles (Display, Headline, Title L, Title M, Body L, Body M, Label L, Label M, Supporting) with their weights. Pixel sizes convert at 1920 px = 960 dp, so 2 px = 1 sp; the factor for the smaller roles is open question 3 in proposal.md, and the existing 16 sp body minimum stays binding until it is answered.
- `TsuyuShapes` maps DS.5 radii (pill, hero 56, banner 48, tile 44, card 40, key 20, halved to dp) and DS.6 cookie and clover shapes (4, 6, 9 and 12 lobes with their amplitudes) as Compose `Shape`s generated from a polar formula, not bitmaps.
- Spacing: the 8 px grid, a 96 × 54 px safe area, the rail at x 40 and sub-screen content at x 224 with width 1600, the hint bar at the bottom, all converted to dp.

Alternative considered: keeping `androidx.tv.material3` colour schemes only. They have no slots for lilac, mint, peach, sun and night, so the extra families would end up as literals in screens.

### 2. Focus treatment

A single `Modifier.tsuyuFocus(shape)` draws a 5 px (2.5 dp) white outline outside the element's own shape plus the DS.7 shadow, without scale or colour change. It replaces the 1.03 scale of `material3-tv-alignment`. Rail entries combine it with the active-entry pill. Compose tests assert that a focused element's bounds equal its resting bounds.

### 3. Components mirror the Penpot components

One composable per Penpot component, same name: `Tile`, `AppCard`, `AppRow`, `MascotBadge`, `RailItem`, `Rail`, `HintKey`, `Hint`, `HintBar`, `IconButton`, `SectionTitle`, `FilterChip`, `StatusHero`, `DiscoverBanner`, `ActionButton`, `ConnectionStep`, plus `ActionGrid` and `HeroButton` when the mockup adds them. Components take already-derived text, tone, icon and availability; they hold no logic and launch nothing. Each sets a stable `testTag`.

`ActionGrid` lays out equal tiles in reading order with a column count derived from the item count (consent: four), and uses `FocusRequester`s so the screen's main action, not the first tile, gets initial focus.

Icons: Material Symbols Rounded (weight 400), imported as vector drawables for the icons the screens use only. They are Apache-2.0; `NOTICE` names them. The mascot stays the existing launcher artwork; the cookie behind it on the home hero is a `TsuyuShapes` cookie at 18 % opacity.

### 4. Section scaffold and rail state

`SectionScaffold(section, hints, content)` draws the collapsed rail, the content area and the hint bar. Rail state is UI state, not domain state: a `RailState` (collapsed or expanded, dimmed) kept in the composable with `rememberSaveable`, plus the last content `FocusRequester` so Right or Back restores it.

- Entering the rail: the leftmost content controls use `focusProperties { left = rail.enter }`; there is no global key interception.
- Opening a section starts its activity with `FLAG_ACTIVITY_CLEAR_TOP | FLAG_ACTIVITY_SINGLE_TOP` and finishes the current sub-screen stack above Home, so Back from any section top returns Home in one press. « Accueil » brings `MainActivity` to front.
- Dimmed rail: the first-launch steps and `AccessActivity`'s consent mode pass `dimmed = true`; rail items are then `focusable(false)` and the hint bar omits « Menu ».
- Hint bar content comes from the focused region (content or rail) and from a per-screen `Hints` value that names the center action and the Back destination as string resources.

Alternative considered: a single activity with Navigation Compose. It would rewrite the consent activity that must open over the caller, and the Android-settings return paths, for no user-visible gain.

### 5. Home hub

`HomeViewModel` keeps its state and gains derived fields: the hero action (at most one), up to three authorized groups with their status from the existing access projection, the discovery entry count from the catalog store, and one tile state per quick tile. The old action column disappears; focus restoration keeps the control-id approach with ids per block (`hero-action`, `app-<group>`, `discover`, `tile-boot`, `tile-updates`, `tile-language`, `tile-pause`, `help`). Store builds omit `tile-updates` through the existing `Distribution` switch.

### 6. Screen families

- **First launch:** the position of « Autoriser » on the left of the Android debugging dialog was seen on an emulator, not on the reference TV, and is not a verified fact in AGENTS.md. It is an assumption until task 1.1 checks it on the TV; the diagram follows the TV's actual layout.
- **First launch steps:** the existing setup states of `HomeViewModel` become assistant steps on the section scaffold with a dimmed rail. The step counter is derived from the state, not stored. The help screen before the Android dialog is a new presentation state before the existing authentication call; « J'ai compris » triggers the call that exists today. The restart-at-boot offer moves from before authentication to after the verified start by reordering the existing persistence disclosure; `PersistenceController` operations are unchanged. Strings saying « restaurer » are no longer used on first-launch states.
- **Consent:** `AccessActivity` consent mode renders the four-choice `ActionGrid`; the duration screen of `temporary-client-access` is removed, and its three grant choices plus refusal map to the same consent transport values.
- **Applications:** `AccessActivity` list mode becomes the « Applications » section with « Autorisées » and « Refusées » tabs and a detail page. The detail page embeds the diagnostics card by reusing `DiagnosticsViewModel` for one identity; `DiagnosticsActivity` is removed as an entry. Where undecided detected apps appear is open question 5.
- **Découvrir:** the filter is a presentation-level `selectedCategory` in `DiscoveryViewModel` applied to already-loaded entries; refresh moves to « Gérer les sources ».
- **Paramètres:** a new lightweight overview screen with tiles « Détails », « Au démarrage », « Pause », « Mises à jour », « Langue ». « Au démarrage » is `PersistenceActivity`; « Mises à jour » is the existing update screen; « Langue » is `LanguageActivity`; « Pause » opens the stop confirmation of `manual-service-stop`; « Détails » reuses the existing details state.
- **Aide:** help content plus « Dépannage », a static list of the existing failure kinds (`StartState` failures and the client-connection failure), each rendering the existing recovery copy and invoking the existing recovery action.

### 7. Copy

Every new or shortened string is added in `values`, `values-fr`, `values-de`, `values-es` and `values-it` in the same commit as its screen. The mockup's French text is the reference for meaning; required warnings from the owning capabilities stay even when the mockup omits them. In particular, the USB-debugging step keeps the explanation that the debugging port is open on the local network but only authorized devices can connect (`local-start`), which the current SETUP.3 board does not show. Catalog summaries stay as published (proposal.md, Non-goals).

### 8. Reconciling boards with the specs

- SET.26 shows « Démarrer » on the update screen when the service is stopped; the spec keeps « Rechercher les mises à jour » available and adds no start action there.
- SET.9 shows focus on the expiry entry; the spec's main-action rule and `boot-persistence` focus rules apply.
- CONS.1 still shows « Autoriser cette fois » next to the duration labels while the mockup is being edited; the spec's four choices apply.
- Boards without a rail on CONS and SETUP predate the rail rule; the spec applies.

## Risks / Trade-offs

- [Larger visual change than earlier rounds] → migrate one screen family per task group, each releasable, with Compose navigation tests and a TV check before moving on.
- [Rail navigation across activities can flash or stack screens] → clear-top intents and a Robolectric activity test that Back from any section top lands on Home in one press; verify on the TV with animations on and off.
- [Default focus on « Toujours autoriser » makes granting faster than before] → it is Sygix's explicit decision; the verified identity, shared-group note and access explanation stay visible before any choice, and Back still refuses.
- [Smaller type roles on a 3 m screen] → open question 3; until answered, the 16 sp minimum holds and is checked by a test on text styles.
- [Bundled font size] → only the upright variable file is bundled, and the release-artifact check records the APK size change.
- [Mockup still changing] → the specs bind behavior; boards are refreshed before implementation (open question 4).

## Migration Plan

No data migration. Order: tokens and components, then the scaffold, then Home, then each section, then first launch and consent. Each step keeps old screens working until replaced. Rollback restores the previous UI only; consent, persistence and language storage are untouched.

Archive order: `manual-service-stop`, `temporary-client-access`, `client-connection-diagnostics` and `multi-store-distribution` (any order allowed by their own dependencies), then this change. Its MODIFIED deltas target the requirement text those changes leave in the current specs (`release-distribution` and `client-connection-diagnostics` only exist after their changes are archived).

## Open Questions

See proposal.md, « Open questions ». None of them changes the component structure; questions 1, 2 and 3 affect the release and resource tasks, question 5 one row group in « Applications ».
