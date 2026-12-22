# Design

## Context

See proposal.md for motivation. Baseline: main at `12c2bc1` (v0.8.0), with the four open changes partly implemented, plus the `code-refactor` change (PR #60), which lands first.

Observed implementation before the refactor:

- **One activity per screen family:** the main activity (Home and guided setup), the consent and access activity, and separate activities for persistence, diagnostics, discovery, language and (standalone only) updates. Home opens each one; there is no shared navigation chrome.
- **Untyped screen model:** screens share a global action enum and generic control and screen types; focus restoration goes through string control ids.
- **Theme:** `ui/theme` holds the previous palette, the system font, a 1.03 focus scale and the components from `material3-tv-alignment`, with some literals still in screens.
- **Discovery:** entries carry a category shown as a label; there is no filter. The official list's refresh sits on the main list.
- **Diagnostics** enumerate installed clients when their screen opens.
- **Artifact check:** `scripts/check-artifacts.sh` counts the update activity's manifest entry in the standalone APK, besides the updater classes in the dex.

The mockup « Tsuyu · Material 3 TV » defines tokens on page 00 (colour families, gradients, Figtree ramp, 1920 × 1080 canvas with a 96 × 54 safe area and an 8 px grid, radii, Expressive shapes, focus, mascot, icons) and components on page 01 (Tile, App card, App row, Mascot badge, Rail item, Rail, Hint key, Hint, Hint bar, Icon button, Section title, Filter chip, Status hero, Discover banner, Action button, Connection step). The action grid and the new hero button are being added to it.

## Goals / Non-Goals

**Goals:**
- One theme and one component set with variants that mirror the Penpot tokens and components, so a board can be checked against code element by element.
- One scaffold that owns the rail, header, safe area and hint bar for every screen.
- Typed state and callbacks per screen, pure presenters, and tests that name behaviors.
- Each task group ships a working app.

**Non-Goals:**
- One host activity carries every section through an in-app back stack; only consent keeps its own activity, because it must open over the requesting app. No navigation library.
- No change to domain operations, deadlines, the server, AIDL or storage.
- No dynamic colour, light theme or font download.

## Decisions

### 1. Tokens as code, named after the mockup

- `ui/theme` holds every colour, gradient, shape, radius, spacing and type value; literals are allowed nowhere else.
- `TsuyuColors` has one entry per DS.1 role: `primary`, `onPrimary`, `primaryContainer`, `onPrimaryContainer`, and the same four for lilac, mint, peach, sun, night and error, plus `background`, `surface`, `surfaceHigh`, `surfaceHighest`, `scrim`, `text`, `muted` and `focus`. Today's mockup values: error `#FF6B6B`, error container `#8C1D18`, on-error-container `#FFDAD6`; night `#9A9EE0`, night container `#1B1F3B`, on-night-container `#C9CBF2`; focus `#FFFFFF`; scrim `#0A0F15` at 60 %. DS.2 gradients become `TsuyuGradients` built from those roles.
- A `Tone` enum (`Sun`, `Primary`, `Mint`, `Lilac`, `Night`, `Neutral`, `Error`) selects the container, content and gradient. « Au démarrage » = `Sun`, « Mises à jour » = `Primary`, « Langue » = `Mint`, « Pause » = `Lilac`, paused state = `Night`, « Détails » = `Neutral`.
- `TsuyuType` defines the nine DS.3 roles with their weights. Pixel sizes convert at 1920 px = 960 dp (2 px = 1 sp). The factor for the smaller roles is open question 2 in proposal.md; the 16 sp body minimum stays binding.
- `TsuyuShapes` maps the DS.5 radii and the DS.6 cookie and clover shapes (4, 6, 9 and 12 lobes with their amplitudes), generated from a polar formula rather than bitmaps.
- Figtree: the upright variable file `Figtree[wght]` (weights 300–900) is bundled in `res/font`, with its SIL OFL 1.1 text added to `NOTICE`. Downloadable fonts were rejected because they need Google Play services, which some TVs and F-Droid users lack.

Alternative considered: `androidx.tv.material3` colour schemes only. They have no slots for lilac, mint, peach, sun and night, so the extra families would end up as literals in screens.

### 2. Focus

A single `Modifier.tsuyuFocus(shape)` draws the DS.7 outline (5 px, i.e. 2.5 dp, in the focus role, outside the shape) plus its shadow, with no scale and no colour change of the element itself. It replaces the 1.03 scale. The outline and its glow fade in and out as focus moves (§9).

Focus targets are typed keys held in a `FocusRegistry` per screen; a screen declares its main action and its fallback order, and `FocusPolicy.neighbour` resolves the next target when the focused one disappears (next row, previous row, active chip, rail, as the specs order it). Both are pure and unit-tested.

### 3. Components with variants

One composable per Penpot component, each with a stable `testTag`:

- `ActionButton(variant = Primary | Tonal | Danger | Text | Hero)`. `Hero` is the filled hero button; there is no separate hero button component.
- `ActionGrid` / `ActionTile`, `Tile`, `AppRow`, `AppCard`, `FilterChip`, `SectionTitle`, `IconButton`, `MascotBadge`, `DiscoverBanner`.
- `StatusHero`, which refuses the `Error` tone by API.
- `StatusLine`, which replaces the old status surface. It colours only its icon and line, never a whole card.
- `ConnectionStep`, `Rail` / `RailItem`, `HintBar` / `Hint` / `HintKey`.
- `QrImage`, which encodes its bitmap off the main thread and shows a placeholder until it is ready.

Components take already-derived text, tone, icon and availability. They hold no logic and launch nothing.

`ActionGrid` lays out equal tiles in reading order, with a column count derived from the item count (consent: four).

Icons are Material Symbols Rounded (weight 400), imported as vector drawables for the icons the screens use only. They are Apache-2.0 and listed in `NOTICE`. The mascot stays the existing launcher artwork; the cookie behind it on the home hero is a `TsuyuShapes` cookie at 18 % opacity.

### 4. Scaffold, host and back stack

- `TsuyuScaffold(section, chrome = None | Full | Dimmed, title, hints, focus, onSection, onBack, content)` is the only owner of the rail, the header, the safe area and the hint bar. Home uses `None`, sections use `Full`, and consent and the first-launch assistant use `Dimmed`, where rail items are not focusable and the hint bar omits « Menu ».
- One host activity renders every section from a `Navigator`, a back stack of typed destinations of about 70 lines, with no navigation library:
  - `push(destination)` records the opener's focus key;
  - `back()` pops and restores that key;
  - `section(entry)` resets the stack to Home plus that section;
  - `back()` on Home finishes the activity.
- The consent activity stays separate and uses the same scaffold with `Chrome.Dimmed`.
- Android settings and external pages are opened with intents from the host. On return, the `Navigator` top stays and focus is restored from its key.
- Rail state (collapsed, expanded) is UI state in the scaffold. Left at the content edge enters the rail through `focusProperties`; there is no global key interception.
- Hint bar content comes from the focused region and the screen's `hints`, which name the center action and the Back destination taken from the `Navigator` (the opener).

Alternative considered: one activity per section with clear-top intents. It duplicates chrome per activity, makes « Back returns to the opener » depend on task flags, and keeps five manifest entries for no user-visible gain.

### 5. Typed screens

Each screen has its own UI state type and typed callbacks, produced by a pure presenter from existing ViewModel flows. The global action enum, the generic control and screen types, and the access and diagnostic control types disappear in the final task. Presenter tests cover states and focus targets; one `<Screen>ScreenTest` per screen checks that it renders and wires callbacks.

### 6. Screen families

- **Applications:** list with « Autorisées », « Refusées » and « Autres » chips, and a detail page per access group. One diagnostics snapshot, refreshed on entry, on « Actualiser l'état » and on live-state change, feeds the list and every detail page, so opening a page does not scan installed packages again.
- **Découvrir:** a presentation-level selected category applied to already-loaded entries; refresh moves to « Gérer les sources », with a retry on empty or unavailable lists.
- **Paramètres:** an overview with « Détails », « Au démarrage », « Pause », « Mises à jour » (standalone only) and « Langue », each a destination of the host. « Pause » opens the existing stop confirmation.
- **Aide:** help content plus « Dépannage », a static list of eight failure kinds, each rendering the existing explanation and a link to the owning screen. A page runs no recovery operation.
- **First launch:** the existing setup states become assistant steps on the scaffold with `Chrome.Dimmed`. The step counter is derived from the steps that will actually be shown. The help screen is a presentation state shown before the existing authentication call while no successful authentication has been recorded; « J'ai compris » makes the call that exists today. The restart-at-boot offer moves after the verified start by reordering the existing persistence explanation; persistence operations are unchanged.
- **Home:** the hub reads the same flows as today plus the access projection and the catalog count; hero state is derived from service, persistence, pause and caller-return state, with exactly one action except during the Android dialog wait.
- **Consent:** the four-choice grid maps its tiles to the existing consent transport values. A tile accepts a center press only if its key-down arrives after the grid was first shown.

### 7. Copy

Every new or shortened string is added in `values`, `values-fr`, `values-de`, `values-es` and `values-it` in the same group as its screen. The mockup's French text is the reference for meaning. Required warnings from the owning capabilities stay even when the mockup omits them: in particular, the USB-debugging step keeps the explanation that the debugging port is open on the local network but only authorized devices can connect (`local-start`), which the current SETUP.3 board does not show. A resource test checks that the first-launch string keys contain no « restaurer » equivalent in any of the five languages. Catalog summaries stay as published.

The position of « Autoriser » in the Android debugging dialog was seen on an emulator, not on the reference TV, and is not a verified fact in AGENTS.md. The spec does not fix it; task 0.2 checks it on the TV and the diagram follows the TV's actual layout.

### 8. Reconciling boards with the specs

- SET.26 shows « Démarrer » on the update screen when the service is stopped; the spec keeps « Rechercher les mises à jour » available and adds no start action there.
- CONS.1 still shows « Autoriser cette fois » next to the duration labels while the mockup is being edited; the spec's four choices apply.
- APP.14 says « Autoriser à nouveau »; the spec uses « Permettre une nouvelle demande ».
- Boards without a rail on CONS and SETUP predate the rail rule; the spec applies.
- The mockup has no « Autres » chip yet; it is added with the board refresh.

### 9. Motion

Durations and easings are tokens in `ui/theme`, next to the colours, so every screen moves the same way:

- **Focus:** the outline and glow cross-fade between elements in about 150 ms. Focus itself moves at once; only its drawing is animated, so holding a direction never lags.
- **State:** the hero's colour family and `StatusLine` cross-fade in about 300 ms.
- **Navigation:** opening a screen slides and fades it in, Back plays the reverse, and a rail section change fades. Each takes about 250 ms. The rail animates its width and scrim.
- **Mascot:** one reaction per pause, resume or verified start, under one second. At rest, one gesture (a blink or a slight tilt) every 20 to 40 s, scheduled by a delay between gestures rather than an infinite animation, so nothing is drawn in between. It runs only while Home is resumed.

Compose reads the system animator duration scale; at 0 the transitions snap and the mascot scheduler does not start. The artwork is moved as a whole or shows closed eyes; it is never stretched or recoloured.

Alternatives considered: a permanent idle loop (rejected: it redraws continuously on a TV that stays on for hours) and an animation library such as Lottie (rejected: a new dependency for a few gestures).

## Risks / Trade-offs

- [Motion makes a low-end TV drop frames] → only alpha, offset and colour are animated, with no blur; task 8.4 checks it on the reference TV, and durations are changed in one place.

- [Larger visual change than earlier rounds] → each task group is releasable and tested before the next one starts.
- [Back-stack regressions] → the `Navigator` rules (push, back with focus restore, rail reset, exit from Home) are covered by a pure `NavigatorTest`, and `FocusPolicy.neighbour` by its own unit test.
- [Default focus on « Toujours autoriser » makes granting faster than before] → Sygix decided it explicitly; the verified identity, shared-group note and access explanation stay visible before any choice, Back still refuses, and an early key press cannot grant.
- [Smaller type roles on a 3 m screen] → open question 2; until it is answered, the 16 sp minimum holds and a test checks it on every text style.
- [Mockup still changing] → the specs bind behavior; boards are refreshed before implementation (open question 3).

## Migration Plan

No data migration.

1. The `code-refactor` change (PR #60) is merged first.
2. This change adds tokens and components, then the scaffold, host and `Navigator`, then sections, first launch, the Home hub and consent. Each step keeps not-yet-migrated screens working through the host, as tasks.md states.
3. The final task removes the five section activities (persistence, diagnostics, discovery, language, update) with their manifest entries, the old presentation types, unused strings and the old layout tests. It also updates `scripts/check-artifacts.sh` to detect the standalone updater from its dex marker instead of the update activity's manifest entry.

Rollback restores the previous UI only; consent, persistence and language storage are untouched.

Archive order: `multi-store-distribution`, `manual-service-stop`, `temporary-client-access` and `client-connection-diagnostics`, then this change.

## Open Questions

See proposal.md, « Open questions ». None of them changes the component or navigation structure. Question 1 affects release notes, question 2 the type tokens, question 3 the board references.
