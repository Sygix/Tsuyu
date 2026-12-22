# Proposal

## Why

Tsuyu's screens grew one feature at a time: Home now stacks every entry in one action column, diagnostics, updates and language each open from there, and several flows are hard to follow with the remote. An emulator run showed concrete problems: first launch says « restaurer » before anything was set up, the restart-at-boot step comes before the TV even authorized Tsuyu, consent needs two presses through « Choisir la durée » with « Refuser » focused, the access list opens scrolled with its title clipped, and nothing tells the user where « Autoriser » sits in the Android debugging dialog.

The Penpot file « Tsuyu · Material 3 TV » now holds a reviewed redesign: a Material 3 Expressive design system, a home hub, a navigation rail for sections and rebuilt screens for every journey. This change specifies the navigation and presentation it introduces, at equal functionality.

## What Changes

- **Home hub without rail.** A full-width status hero with the mascot and the single main action of the current state, a block of up to three authorized apps with « Tout voir », a « Découvrir plus d'applications » banner, quick tiles (« Au démarrage », « Mises à jour », « Langue », « Pause ») with « Tous les paramètres » opening the « Paramètres » overview, and a help button. Every home block maps to a rail entry with the same icon and name.
- **Navigation rail on every other screen**, consent and first launch included, with five entries: « Accueil », « Applications », « Découvrir », « Paramètres », « Aide ». It is collapsed while focus is in the content and expands over a 60 % scrim when the user presses Left at the content edge. On consent and in the first-launch assistant it is dimmed and cannot take focus.
- **Remote hint bar** at the bottom of every screen except Home, naming the keys that act on the current focus and where Back goes.
- **One Back rule:** Back returns to the screen that opened the current one; choosing a rail entry resets the path to Home → that section; Back on Home leaves the app; on consent Back refuses.
- **« Paramètres » merges the service and settings screens:** « Détails », « Au démarrage » (with authorization renewal and expiry), « Pause », « Mises à jour » (standalone builds only, with the release-notes QR code and « Dernière vérification ») and « Langue ». « Détails » also carries a quiet « À propos » card that credits Sygix, with a QR code to github.com/Sygix.
- **Connection diagnostics move into each access group's detail page** as a « Connexion » card. « Applications » gets three chips: « Autorisées », « Refusées » and « Autres », the last for detected apps that never asked. There is no separate diagnostics entry.
- **First launch is reordered:** welcome → developer options → USB debugging → a help screen showing where « Autoriser » is in the Android dialog (only until Tsuyu has authenticated once) → waiting for that dialog → Tsuyu starting → Tsuyu ready, with the optional « Relancer Tsuyu à chaque démarrage de la TV » step offered last. First setup is done at the first verified start; later start and recovery flows stay on the Home hero. First launch never says « restaurer ».
- **Consent offers four equal choices** in an action grid: « Toujours autoriser » (initial focus), « Jusqu'à la déconnexion », « Jusqu'à l'arrêt de Tsuyu », « Refuser ». The « Choisir la durée » step is removed; Back still means refuse; a key press that began before the screen appeared grants nothing. This reverses the current rule that refusal holds the initial focus.
- **Action grid:** three or more choices of the same kind show as equal compact tiles, never one choice at a lower level than the others.
- **Visual rules:** design-system colour roles (including the Night and Error families), Figtree typography roles, Expressive shapes and an outline focus that changes neither size nor colour. The error role marks only the failing line, icon or badge, never a whole card or hero, and text on an error container uses the on-error-container role. Red means a failed action or a Tsuyu that cannot work until it is fixed, yellow something unconfirmed, in progress or worth attention, and a state keeps its colour on every screen. Text that must be read is at least 16 sp. Destructive actions that run without confirmation never hold the default focus.
- **Motion:** short transitions on focus (outline and glow), state and screen changes, a home mascot that reacts to pause, resume and start and makes an occasional gesture at rest, and no motion at all when Android animations are disabled. This replaces the rule that idle screens never animate, for the home mascot only.
- **Language choice through Android's per-app languages** (AppCompat) instead of Tsuyu's own store, if the added APK size stays within the limit in design.md §10. Choices already made are kept. A language that could not be applied is no longer reported as an error: « Langue » shows the language actually in use.
- **Clearer problems, in simple words:**
  - « Mises à jour » says why the last attempt failed while the version stays offered.
  - When Android asks for the authorization again, the waiting screen says so, and « Dépannage » explains it.
  - Home shows a very short notice after a problem erased authorizations, startup settings or added sources.
  - No message mentions a key, a file or a reinstall of Tsuyu.
- **« Applications » follows installs and uninstalls** on the TV by itself; « Actualiser l'état » is no longer needed for that.
- **Plain wording:** shorter, non-technical strings in all five languages, for example « Permettre une nouvelle demande » for a refused app, since it grants nothing.
- **New navigation over existing content, called out because it is not a new feature:**
  - « Aide » → « Dépannage » lists eight existing startup and connection problems; each page explains the cause and links to the screen that owns the fix, running nothing itself.
  - « Découvrir » adds « Toutes », « Outils » and « Personnalisation » filter chips over the category every catalog entry already carries.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `tv-navigation`: modifies the focus contract and Back rule, presentation and visual roles, composition, the permission surface, operation feedback, brand identity and language selection. Adds the status colours, the problem messages, the lost settings notice, the author credit, interface motion, the home hub, the navigation rail, the hint bar, the action grid, the first-launch assistant and help with troubleshooting.
- `client-access`: four-choice consent with « Toujours autoriser » focused and no duration step; « Applications » with three chips and a detail page per access group.
- `local-start`: « Explicit service shutdown and resume » (added by the open `manual-service-stop` change) gets its new entry points and the « Reprendre » label.
- `boot-persistence`: restart-at-boot preparation is offered after the first verified start; its status and controls live in « Paramètres » › « Au démarrage ».
- `self-update`: the update screen opens from « Paramètres » and the home tile, keeps the release-notes QR code, shows « Dernière vérification » and the reason of a failed attempt next to the offer.
- `compatible-app-discovery`: category filter chips, refresh moved to the sources screen, a retry on empty or unavailable lists, and a page that opens once its source and domain were shown, however tall they are.
- `client-connection-diagnostics` (added by the open `client-connection-diagnostics` change): diagnostics are shown in each detail page, undecided apps under « Autres », and the list follows installs and uninstalls.
- `release-distribution` (added by the open `multi-store-distribution` change): store builds also omit the update tile from « Paramètres ».

## Dependencies

- **The `code-refactor` change (PR #60) lands first.** It is a separate, behavior-preserving OpenSpec change in its own PR that prepares the code (typed per-screen state, shared components) without visible change. Implementation of this change starts once it is merged.
- **`damaged-storage` and `damaged-adb-key` land first.** They decide what restarts from empty and when the key is replaced, and deliberately show no message. This change only adds the messages.
- Builds on the current specs on main and on four open changes. It restyles their screens and refers to their behavior instead of redefining it:
  - `manual-service-stop`: the stop, pause and resume semantics are unchanged; this change only moves the entry points and renames the paused action « Reprendre ».
  - `temporary-client-access`: the two temporary lifetimes are unchanged; this change replaces its duration step with the four-choice grid and modifies the requirements it last wrote.
  - `client-connection-diagnostics`: evidence, read-only rules and recovery are unchanged; this change moves the screen into the detail pages.
  - `multi-store-distribution`: variants and updater exclusion are unchanged; this change modifies its « Update screen navigation » and « Store home navigation » requirements.
- **Archive order:** `multi-store-distribution`, `manual-service-stop`, `temporary-client-access` and `client-connection-diagnostics`, `damaged-storage` and `damaged-adb-key` in any order, then this change. Its MODIFIED deltas target the requirement text those changes leave in the current specs.
- `material3-tv-alignment` (archived) set the previous visual foundation; this change replaces its palette, focus treatment and two-column rule where stated.

## Non-goals

- **No new product features.** New settings, new privileged operations, new access durations, new Shizuku API behavior and new stored data are out of scope, except one marker per lost setting for the Home notice (design.md §11). The « Dépannage » list, the « Autres » chip and the discovery filters are new navigation over existing content.
- **Later ideas, with nothing shown or built for them:** exporting and importing Tsuyu's settings, and finer permissions per app. An authorized app keeps full access.
- **Catalog summaries stay in English.** The discovery feed (`apps.json`) has no translated fields, so app summaries show as published. Translated summaries need a feed format change, deferred to a later discovery change.
- **The mockup itself is not localized.** The Penpot boards show the rail in French on screens mocked in English; the app translates every string in all five languages.
- **Apps that give up while consent is open** (some clients stop waiting): handled later in code as its own change, after this one.
- **Reproducing Android-owned screens.** The Android debugging dialog and system settings stay system surfaces; the help screen only shows a diagram of the dialog.
- **Light theme and user-selectable themes:** deferred to a later visual change, to be proposed only after this redesign is validated on the TV; not on the current roadmap.
- **Touch or pointer input:** out of scope for every phase; Tsuyu targets TV remotes.
- **Pixel-exact layout.** The specs describe behavior and design-system roles; sizes and positions come from the mockup and the design-system tokens.

## Open questions

1. **Board codes:** the HOME, SETUP, CONS, APP, DISC, SET and AIDE codes cited in this change match the mockup today, while it is still being edited (rail on consent and first launch, action grid, hero button, « Autres » chip, consent labels). Renumbering is expected; the specs bind behavior, not board numbers, and the board references are refreshed before implementation starts.

## Release

Sygix decided that the redesign ships in one release. The task groups are merged one after the other and each leaves a working app, but no version is published from main between the first group and the last. An urgent fix during that time starts from the last released tag.

## Impact

- **Code:** every screen in `ui/`, `access/`, `persistence/`, `diagnostics/`, `discovery/` and `language/`, plus `ui/theme`. One host activity carries every section with a Navigation 3 back stack; the consent activity stays separate. Five section activities and their manifest entries go away.
- **Resources:** new and shortened strings in `values`, `values-fr`, `values-de`, `values-es` and `values-it`; the Figtree font, bundled under the SIL Open Font License 1.1 (designer Erik Kennedy) with its licence text in `NOTICE`; Material Symbols Rounded icons (Apache-2.0) as vector drawables.
- **Dependencies:** AndroidX Navigation 3 with its ViewModel add-on and AndroidX AppCompat (all Apache-2.0), and the kotlinx.serialization compiler plugin.
- **Build checks:** `scripts/check-artifacts.sh` stops relying on the update activity's manifest entry.
- **Docs:** `DESIGN.md` (screens, navigation, visual language) and `README.md`.
- **No change** to the server, AIDL, adb protocol or the Shizuku API. The authorization, startup and catalog stores only gain the marker of design.md §11. The language choice moves to Android's per-app storage.
- **Reference:** Penpot file « Tsuyu · Material 3 TV », pages 00 Design System, 01 Components, 02 Accueil, 03 Premier lancement, 04 Consentement, 05 Applications, 06 Découvrir, 07 Paramètres and 08 Aide. The written specs take precedence over static boards.
