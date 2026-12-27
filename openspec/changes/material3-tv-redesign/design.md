# Design

## Context

See proposal.md for motivation. Baseline: v0.8.1, with `code-refactor`, `standard-libraries` and the earlier changes archived.

The owner replaced the reference-TV checks by the TV emulator for this release. After the release, the owner accepted the size of the interface and the Home layout on a real TV, where Tsuyu also came back by itself after a restart. The TCL dialog layout, the legibility of the other screens and the smoothness of the motion stay unverified.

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
- Each task group leaves a working app on main; the redesign is published once, in one release.

**Non-Goals:**
- One host activity carries every section through an in-app back stack; only consent keeps its own activity, because it must open over the requesting app.
- No change to domain operations, deadlines, the server, AIDL or storage, except one marker per lost setting (§11).
- No dynamic colour, light theme or font download.

## Decisions

### 1. Tokens as code, named after the mockup

- `ui/theme` holds every colour, gradient, shape, radius, spacing and type value; literals are allowed nowhere else.
- `TsuyuColors` has one entry per DS.1 role: `primary`, `onPrimary`, `primaryContainer`, `onPrimaryContainer`, and the same four for lilac, mint, peach, sun, night and error, plus `background`, `surface`, `surfaceHigh`, `surfaceHighest`, `scrim`, `text`, `muted` and `focus`. Today's mockup values: error `#FF6B6B`, error container `#8C1D18`, on-error-container `#FFDAD6`; error line `#FF9C9C`, the lighter red of a failing line or small icon, because the error accent misses the contrast of the raised and tinted surfaces; night `#9A9EE0`, night container `#1B1F3B`, on-night-container `#C9CBF2`; focus `#FFFFFF`; scrim `#0A0F15` at 60 %. DS.2 gradients become `TsuyuGradients` built from those roles.
- A `Tone` enum (`Sun`, `Primary`, `Mint`, `Lilac`, `Night`, `Neutral`, `Error`) selects the container, content and gradient. « Au démarrage » = `Sun`, « Mises à jour » = `Primary`, « Langue » = `Mint`, « Pause » = `Lilac`, paused state = `Night`, « Détails » = `Neutral`.
- Status colours are separate from section tones: one pure function maps a state to `Failure` (error role), `Attention` (sun role) or none, and the list, the page, Home and « Dépannage » all call it.
- `TsuyuType` defines the nine DS.3 roles with their weights. Pixel sizes convert at 1920 px = 960 dp (2 px = 1 sp). The canvas is 960 × 540 dp whatever the size of the TV, so proportions are the same everywhere. Body M (15 sp), Label L (14 sp) and Label M (13 sp) are raised to 16 sp, and weight and colour keep them apart. Supporting stays at 12 sp for secondary aids only, such as the hint bar; tile states and notes that the mockup draws with it use Label M. The owner kept these sizes after a trial on a real TV; any later change of size is made here.
- `TsuyuShapes` maps the DS.5 radii and the DS.6 cookie and clover shapes (4, 6, 9 and 12 lobes with their amplitudes), generated from a polar formula rather than bitmaps.
- Figtree: the upright variable file `Figtree[wght]` (weights 300–900) is bundled in `res/font`, with its SIL OFL 1.1 text added to `NOTICE`. Downloadable fonts were rejected because they need Google Play services, which some TVs and F-Droid users lack.

Alternative considered: `androidx.tv.material3` colour schemes only. They have no slots for lilac, mint, peach, sun and night, so the extra families would end up as literals in screens.

### 2. Focus

The DS.7 outline (5 px, i.e. 2.5 dp, in the focus role, outside the shape) and its shadow are the `border` and `glow` of tv-material's interactive components, with `scale` set to none and the same colours at rest and in focus. This replaces the 1.03 scale. tv-material switches border and glow at once, so `tsuyuFocus(interactionSource, shape)` supplies them with an animated opacity (§9); it is the only custom focus drawing, with one exception: a button without a background (`ActionVariant.Text`) has no outline or glow, because they would show a shape that is not there and slide under its neighbours. Its label takes the focus role and an underline, with the same fade.

Focus targets are typed keys, and a screen declares its main action and its fallback order. Compose `focusRestorer` returns to the last focused child of a list, grid or chip row. It does not cover a focused item that disappeared: there, `FocusPolicy.neighbour` from the code refactor resolves the next target (next row, previous row, active chip, rail, as the specs order it). It gains two things for the redesign: `before` defaults to an empty list, so a static list passes only its current items; and `fallback` is told whether the wanted key was known, so callers stop testing « unknown key » and « no neighbour left » themselves. It stays pure and unit-tested.

### 3. Components with variants

One composable per Penpot component, each with a stable `testTag`. Each is a thin variant over tv-material where that can render the approved mockup:

| Component | Built on |
|---|---|
| `ActionButton`, `IconButton` | `Button`, `IconButton` |
| `AppCard` | `Card` |
| `AppRow` | clickable `Surface`: `ListItem` always reports a selection state |
| `ActionTile`, `Tile`, `DiscoverBanner` | clickable `Surface`: no tv-material component has their layout |
| `FilterChip` | selectable `Surface`: tv-material's `FilterChip` is still experimental |
| `Rail`, `RailItem` | `ModalNavigationDrawer`, `NavigationDrawerItem` |
| `StatusHero`, `StatusLine`, `ConnectionStep`, `HintBar`, `MascotBadge`, `SectionTitle` | non-interactive `Surface` and `Text`: no equivalent |

- `ActionButton(variant = Primary | Danger | Text | Hero)`. `Hero` is the filled hero button; there is no separate hero button component.
- `StatusHero`, which never takes the `Error` tone: it shows the neutral surface instead, so a failure state cannot crash a screen.
- `StatusLine`, which replaces the old status surface. It colours only its icon and line, never a whole card.
- `Rail`: the drawer opens when it takes focus. Its scrim appears at once and it does not handle Back, so the scaffold passes an animated 60 % scrim and closes it on Back.
- `QrImage`, which encodes its bitmap off the main thread and shows a placeholder until it is ready.

Components take already-derived text, tone, icon and availability. They hold no logic and launch nothing.

`ActionGrid` lays out equal tiles in reading order, with a column count derived from the item count (consent: four).

Icons are Material Symbols Rounded (weight 400), imported as vector drawables for the icons the screens use only. They are Apache-2.0 and listed in `NOTICE`. The mascot stays the existing launcher artwork; the cookie behind it on the home hero is a `TsuyuShapes` cookie at 18 % opacity.

### 4. Scaffold, host and back stack

- `TsuyuScaffold(section, chrome = None | Full | Dimmed, title, hints, focus, onSection, onBack, content)` is the only owner of the rail, the header, the safe area and the hint bar. Home uses `None`, sections use `Full`, and consent and the first-launch assistant use `Dimmed`, where rail items are not focusable and the hint bar omits « Menu ».
- One host activity renders every section with Navigation 3 (`navigation3-runtime`, `navigation3-ui`, `lifecycle-viewmodel-navigation3`; stable, minSdk 24, below our 28). `NavDisplay` shows the top of a list of `@Serializable` typed keys kept by `rememberNavBackStack`, so the path survives recreation and process death.
- Navigation 3 leaves D-pad focus to the app. `TsuyuBackStack`, a thin layer over that list, holds the rules:
  - `open(destination)` records the opener's focus key;
  - `back()` pops and restores that key;
  - `section(entry)` resets the stack to Home plus that section, with Home's focus key set to the matching block;
  - `back()` on Home finishes the activity.
- **ViewModels are scoped per destination** with `rememberViewModelStoreNavEntryDecorator`, after the default saved-state decorator: created when the destination opens, cleared when it leaves the stack. The « Applications » list, each detail page and each consent request therefore still get their own `screenIo()`, and calls stuck since an earlier visit cannot block the next one.
- **Opening a screen is a back-stack change.** The screen-opening events of the code refactor go away; closing and opening Android settings stay one-shot events.
- The consent activity stays separate and uses the same scaffold with `Chrome.Dimmed`.
- Android settings and external pages are opened with intents from the host. On return, the top of the stack stays and focus is restored from its key.
- Rail state (collapsed, expanded) is UI state in the scaffold. Left at the content edge enters the rail through `focusProperties`; there is no global key interception. The rail refuses focus that comes from any other direction: when a focused control is removed, Android looks for a new focus by itself and would otherwise land on the rail and open it. That focus rests on the content, without a mark, until the scaffold places it.
- Hint bar content comes from the focused region and the screen's `hints`, which name the center action and the Back destination taken from the back stack (the opener).

Alternative considered: one activity per section with clear-top intents. It duplicates chrome per activity, makes « Back returns to the opener » depend on task flags, and keeps five manifest entries for no user-visible gain. A hand-written `Navigator` was also rejected: it would need its own ViewModel store and saved state per destination, and its own transitions.

### 5. Typed screens

Each screen has its own UI state type and typed callbacks, produced by a pure presenter from existing ViewModel flows. The global action enum, the generic control and screen types, and the access and diagnostic control types disappear in the final task. Presenter tests cover states and focus targets; one `<Screen>ScreenTest` per screen checks that it renders and wires callbacks.

### 6. Screen families

- **Applications:** list with « Autorisées », « Refusées » and « Autres » chips, and a detail page per access group. One diagnostics snapshot, refreshed on entry, on a package change, on « Actualiser l'état » and on live-state change, feeds the list and every detail page, so opening a page does not scan installed packages again. The graph holds the snapshot value, because a detail page opened from Home has no list below it; each ViewModel refreshes it through its own `screenIo()`.
  - **Package changes:** while « Applications » or a detail page is on screen, the app registers its own receiver for package added, removed, changed and replaced. Each broadcast asks for one snapshot, and requests that arrive meanwhile are merged. The server's existing package watch is not enough: on the emulator (API 28 and 34) the list did not follow installs. The app already has `QUERY_ALL_PACKAGES`, so no permission is added. Task 0.4 checks the broadcasts on the TV.
  - **During a refresh** the current rows stay on screen, and focus is kept by app identity, with `FocusPolicy.neighbour` when that app is gone.
- **Découvrir:** a presentation-level selected category applied to already-loaded entries; refresh moves to « Gérer les sources », with a retry on empty or unavailable lists. « Ouvrir la page officielle » opens nothing until the source and domain of that destination were shown. The screen reports what is visible, and the ViewModel decides at the click from its live state, never from a value captured by an earlier frame. The identity counts as shown once each part of it was visible, so a block taller than the visible area no longer blocks the action. A changed destination must be shown again.
- **Paramètres:** an overview with « Détails », « Au démarrage », « Pause », « Mises à jour » (standalone only) and « Langue », each a destination of the host. « Pause » opens the existing stop confirmation. « Détails » ends with the « À propos » card, whose « Afficher le QR code » opens a page built on `QrImage` (SET.3 to SET.6 and SET.33). The address is a constant; nothing is fetched.
- **Aide:** help content plus « Dépannage », a static list of eight failure kinds, each rendering the existing explanation and a link to the owning screen. A page runs no recovery operation.
- **First launch:** the existing setup states become assistant steps on the scaffold with `Chrome.Dimmed`. The step counter is derived from the steps that will actually be shown. The help screen is a presentation state shown before the existing authentication call while no successful authentication has been recorded; « J'ai compris » makes the call that exists today. The restart-at-boot offer moves after the verified start by reordering the existing persistence explanation; persistence operations are unchanged.
- **Home:** the hub reads the same flows as today plus the access projection and the catalog count; hero state is derived from service, persistence, pause and caller-return state, with exactly one action except during the Android dialog wait.
- **Consent:** the four-choice grid maps its tiles to the existing consent transport values. A tile accepts a center press only if its key-down arrives after the grid was first shown.

### 7. Copy

Every new or shortened string is added in `values`, `values-fr`, `values-de`, `values-es` and `values-it` in the same group as its screen. The mockup's French text is the reference for meaning. Required warnings from the owning capabilities stay even when the mockup omits them: in particular, the USB-debugging step keeps the explanation that the debugging port is open on the local network but only authorized devices can connect (`local-start`), which the current SETUP.3 board does not show. A resource test checks that the first-launch string keys contain no « restaurer » equivalent in any of the five languages. Catalog summaries stay as published.

The position of « Autoriser » in the Android debugging dialog was seen on an emulator, not on the reference TV, and is not a verified fact in AGENTS.md. The spec does not fix it; the diagram marks « Autoriser » without claiming where the TV draws it.

### 8. Reconciling boards with the specs

- SET.26 shows « Démarrer » on the update screen when the service is stopped; the spec keeps « Rechercher les mises à jour » available and adds no start action there.
- CONS.1 still shows « Autoriser cette fois » next to the duration labels while the mockup is being edited; the spec's four choices apply.
- APP.14 says « Autoriser à nouveau »; the spec uses « Permettre une nouvelle demande ».
- Boards without a rail on CONS and SETUP predate the rail rule; the spec applies.
- The mockup has no « Autres » chip yet; it is added with the board refresh.
- Problem states are on HOME.20 to HOME.23, SETUP.11, SET.34, SET.35 and AIDE.6. The several-losses notice has no board: it is HOME.20 with another text.

### 9. Motion

Durations and easings are tokens in `ui/theme`, next to the colours, so every screen moves the same way:

- **Focus:** the outline and glow cross-fade between elements in about 150 ms. Focus itself moves at once; only its drawing is animated, so holding a direction never lags.
- **State:** the hero's colour family and `StatusLine` cross-fade in about 300 ms.
- **Navigation:** opening a screen slides and fades it in, Back plays the reverse, and a rail section change fades. Each takes about 250 ms and is set through `NavDisplay`'s `transitionSpec` and `popTransitionSpec`, which read the last `TsuyuBackStack` operation to tell Back from « Accueil » in the rail. `NavDisplay` does not block input meanwhile; the new screen takes focus as soon as it is composed, so a press never reaches the leaving one. The rail's scrim fades in the same time; its width follows the drawer's own animation, which has no duration setting.
- **Mascot:** one reaction per pause, resume or verified start, under one second. At rest, one gesture (a blink or a slight tilt) every 20 to 40 s, scheduled by a delay between gestures rather than an infinite animation, so nothing is drawn in between. It runs only while Home is resumed.

Compose reads the system animator duration scale; at 0 the transitions snap and the mascot scheduler does not start. The artwork is moved as a whole or shows closed eyes; it is never stretched or recoloured.

Alternatives considered: a permanent idle loop (rejected: it redraws continuously on a TV that stays on for hours) and an animation library such as Lottie (rejected: a new dependency for a few gestures).

### 10. Language

The current code stays: the language gateway, its store, its write barrier and `LocalizedActivity`. Every activity that shows Tsuyu's screens extends `LocalizedActivity`, including the new host. Storage, deadlines and the reporting of a failed or late save do not change; only the « Langue » screen is redesigned.

Alternative rejected: AppCompat per-app languages with `autoStoreLocales`. It would have removed about 460 production lines and the asynchronous read before the first screen, but only if it added at most 0.5 MB to each release APK. Measured with AppCompat 1.8.0, its theme, its storage service and one `setApplicationLocales` call, it adds 555,520 bytes to both variants: standalone from 4,246,826 to 4,802,346 bytes, store from 4,050,530 to 4,606,050 bytes.

### 11. Problem messages

- **Failed update attempt:** the cause is already stored with the last result; today the presenter drops it when a version is offered. It becomes a separate `StatusLine` next to the offer. No new data.
- **Android asks again:** shown while the start waits for the Android dialog, if the existing records hold a successful authentication or start. No new data, and no need to know whether the key was replaced, expired or was revoked: the sentence is true in each case.
- **Lost settings:** the corruption handler of the `persistence`, `consent` and `discovery` stores returns a content that holds only one boolean, `lost`, instead of an empty one. The marker is written with the reset itself, so neither can exist without the other, and a loss in the background waits for Home. Everything else reads that content as empty. The language and update stores keep `emptyOnCorruption`.
- **When it disappears:** the markers that Home displayed become `false` when Home stops being the visible screen, with a bounded write. Recreating the activity does not count as leaving. A startup marker kept as `false` still tells that Tsuyu was used before, so the first launch never comes back.
- **Header notice:** one non-interactive component, the pill that already shows « Mis à jour vers X », with one pure function choosing which notice is shown. An update notice that had to wait is not marked as shown.

Alternatives considered: keeping the notice until the user opens the matching section (rejected: it would stay for months for someone who does not care), and a separate file for the markers (rejected: one more file that can be damaged, not written together with the reset).

## Risks / Trade-offs

- [The notice cannot know what the damaged file held] → a user who never added a source may read that added sources were lost. Sygix accepted this: knowing it would need a second copy of the data.
- [Motion makes a low-end TV drop frames] → only alpha, offset and colour are animated, with no blur; task 9.10 checks it on a real TV, and durations are changed in one place.

- [Larger visual change than earlier rounds, in one release] → each task group leaves a working app and is tested before the next one starts. Main is not published in between; an urgent fix starts from the last released tag.
- [Back-stack regressions] → the `TsuyuBackStack` rules (open, back with focus restore, rail reset, exit from Home) are covered by a pure `TsuyuBackStackTest`, and `FocusPolicy.neighbour` by its own unit test.
- [Default focus on « Toujours autoriser » makes granting faster than before] → Sygix decided it explicitly; the verified identity, shared-group note and access explanation stay visible before any choice, Back still refuses, and an early key press cannot grant.
- [Text raised to 16 sp takes more room than on the boards] → blocks grow and scroll as the specs require; the owner kept the sizes after a trial of Home on a real TV, and task 9.10 checks the other screens.
- [Mockup still changing] → the specs bind behavior; boards are refreshed before implementation (open question 1).

## Migration Plan

No data migration is needed.

1. The `code-refactor` change (PR #60), `damaged-storage` and `damaged-adb-key` are merged first.
2. This change adds tokens and components, then the scaffold, host and back stack, then sections, first launch, the Home hub and consent. Each step keeps not-yet-migrated screens working through the host, as tasks.md states.
3. The final task removes the five section activities (persistence, diagnostics, discovery, language, update) with their manifest entries, the old presentation types, unused strings and the old layout tests. It also updates `scripts/check-artifacts.sh` to detect the standalone updater from its dex marker instead of the update activity's manifest entry.

Rollback restores the previous UI only; consent and persistence storage are untouched.

Archive order: `multi-store-distribution`, `manual-service-stop`, `temporary-client-access` and `client-connection-diagnostics`, `damaged-storage` and `damaged-adb-key` in any order, then this change.

## Open Questions

See proposal.md, « Open questions ». The remaining one only affects the board references.
