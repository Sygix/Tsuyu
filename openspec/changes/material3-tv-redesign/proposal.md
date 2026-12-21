# Proposal

## Why

Tsuyu's screens grew one feature at a time: Home now stacks every entry in one action column, diagnostics, updates and language each open from there, and several flows are hard to follow with the remote. An emulator run showed concrete problems: first launch says « restaurer » before anything was set up, the restart-at-boot step comes before the TV even authorized Tsuyu, consent needs two presses through « Choisir la durée » with « Refuser » focused, the access list opens scrolled with its title clipped, and nothing tells the user that « Autoriser » sits on the left of the Android debugging dialog.

The Penpot file « Tsuyu · Material 3 TV » now holds a reviewed redesign: a Material 3 Expressive design system, a home hub, a navigation rail for sub-sections and rebuilt screens for every journey. This change specifies the navigation and presentation it introduces, at equal functionality.

## What Changes

- **Home hub without rail.** A full-width status hero with the mascot and one contextual action, a block of up to three authorized apps, a « Découvrir plus d'applications » banner, quick tiles (« Au démarrage », « Mises à jour », « Langue », « Pause ») and a help button. Every home block maps to a rail entry with the same icon and name.
- **Navigation rail on every other screen**, first launch and consent included, with five entries: « Accueil », « Applications », « Découvrir », « Paramètres », « Aide ». It is collapsed while focus is in the content, expands over a 60 % scrim when the user presses Left at the content edge, and is dimmed and unusable until first setup is done.
- **Remote hint bar** at the bottom of every screen except Home, naming the keys that act on the current focus.
- **Three-level tree** (Home → section → detail). Back goes detail → section → Home and never leaves the app from a section.
- **« Paramètres » merges the service and settings screens:** details, « Au démarrage » (with authorization renewal and expiry), « Pause », « Mises à jour » (standalone builds only, with the release-notes QR code and « Dernière vérification ») and « Langue ».
- **Connection diagnostics move into each app's detail page** as a « Connexion » card. There is no separate diagnostics entry.
- **First launch is reordered:** welcome → developer options → USB debugging → a help screen showing where « Autoriser » is in the Android dialog → waiting for that dialog → Tsuyu starting → Tsuyu ready, with the optional « Relancer Tsuyu à chaque démarrage de la TV » step offered last. First launch never says « restaurer ».
- **Consent offers four equal choices** in an action grid: « Toujours autoriser » (initial focus), « Jusqu'à la déconnexion », « Jusqu'à l'arrêt de Tsuyu », « Refuser ». The « Choisir la durée » step is removed; Back still means refuse. This reverses the current rule that refusal holds the initial focus.
- **Action grid:** screens with three or more actions show them as equal compact tiles, never one choice at a lower level than the others.
- **Visual rules:** design-system colour roles (including the Night and Error families), Figtree typography roles, Expressive shapes and a white-outline focus that changes neither size nor colour. Error colour marks only the failing line, icon or badge, never a whole card or hero, and text on an error container is always `#FFDAD6`. Destructive actions that run without confirmation never hold the default focus.
- **Plain wording:** shorter, non-technical strings in all five languages.
- **New navigation over existing content, called out because it is not a new feature:**
  - « Aide » → « Dépannage » lists the existing recovery explanations, one entry per startup problem, each with its existing fix action.
  - « Découvrir » adds « Toutes », « Outils » and « Personnalisation » filter chips over the category every catalog entry already carries.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `tv-navigation`: modifies the focus contract, the presentation and visual-role requirements, the composition and permission-surface requirements, brand identity and the language entry point. Adds the home hub, the navigation rail, the hint bar, the action grid, the first-launch assistant and help with troubleshooting.
- `client-access`: four-choice consent with « Toujours autoriser » focused and no duration step; the access list becomes the « Applications » section with a detail page per app.
- `boot-persistence`: restart-at-boot preparation is offered after the first verified start; its status and controls live in « Paramètres » › « Au démarrage ».
- `self-update`: the update screen opens from « Paramètres » and the home quick tile, keeps the release-notes QR code and shows « Dernière vérification ».
- `compatible-app-discovery`: category filter chips and the sources screen as the place for refresh; remote navigation of the rebuilt screens.
- `client-connection-diagnostics` (added by the open `client-connection-diagnostics` change): diagnostics are reached from each app's detail page instead of a Home entry.
- `release-distribution` (added by the open `multi-store-distribution` change): store builds also omit the update entry from « Paramètres ».

## Dependencies

- Builds on the current specs on main and on the four open changes. It restyles their screens and refers to their behavior instead of redefining it:
  - `manual-service-stop`: the stop confirmation, pause and resume semantics are unchanged; this change only places « Arrêter Tsuyu » in the home « Pause » tile, the « Paramètres » « Pause » tile and the details screen.
  - `temporary-client-access`: the two temporary lifetimes are unchanged; this change replaces its duration step with the four-choice grid and modifies the requirements it last wrote.
  - `client-connection-diagnostics`: evidence, read-only rules and recovery are unchanged; this change moves the screen into the app detail page.
  - `multi-store-distribution`: variants and updater exclusion are unchanged; this change modifies its « Update screen navigation » and « Store home navigation » requirements.
- **Archive order:** archive the four open changes first, then this one. Its MODIFIED deltas target the requirement text those changes leave in the current specs.
- `material3-tv-alignment` (archived) set the previous visual foundation; this change replaces its palette, focus treatment and two-column rule where stated.

## Non-goals

- **No new product features.** New settings, new privileged operations, new access durations, new Shizuku API behavior and new storage are out of scope. The « Dépannage » list and the discovery filters are new navigation over existing content, as stated above.
- **Catalog summaries stay in English.** The discovery feed (`apps.json`) has no translated fields, so app summaries show as published. Translated summaries need a feed format change, deferred to a later discovery change.
- **The mockup itself is not localized.** The Penpot boards show the rail in French on screens mocked in English; the app translates every string in all five languages.
- **Apps that give up while consent is open** (some clients stop waiting): unchanged here, handled later in code as its own change.
- **Reproducing Android-owned screens.** The Android debugging dialog and system settings stay system surfaces; the help screen only shows a diagram of the dialog.
- **Light theme, user-selectable themes and touch or pointer input.** Tsuyu stays dark-only and remote-only.
- **Pixel-exact layout.** The specs describe behavior and design-system roles; sizes and positions come from the mockup and the design-system tokens.

## Open questions

1. **Release strategy:** ship the redesign in one release, or behind a build or runtime flag screen family by screen family. The tasks are ordered so that each step ships a working app either way.
2. **Figtree bundling:** Figtree is licensed under the SIL Open Font License 1.1 (Google Fonts, designer Erik Kennedy), which allows bundling in an AGPL-3.0 app if the font keeps its licence text and is not sold alone. Confirm bundling the variable `Figtree[wght]` file (300–900) in the APK, with its OFL text added to `NOTICE`, instead of downloadable fonts, which need Google Play services that some TVs and F-Droid users do not have.
3. **Type ramp and the 16 sp minimum:** at the reference density (1920 px canvas = 960 dp), the design-system roles Body M (30 px), Label L (28 px), Label M (26 px) and Supporting (24 px) fall below the current 16 sp body-text minimum. Either scale the ramp when converting to sp, or relax the minimum for labels and supporting text. The current minimum stays binding until this is decided.
4. **Board codes:** the HOME, SETUP, CONS, APP, DISC, SET and AIDE codes cited in this change match the mockup today, while it is still being edited (rail on consent and first launch, action grid, hero button, consent labels). Renumbering is expected; the specs bind behavior, not board numbers, and the board references are refreshed before implementation starts.
5. **Detected apps that never asked for access:** the diagnostics screen lists them today. The « Applications » mockup only has « Autorisées » and « Refusées » tabs. Choose where they appear: a third tab, a group under « Autorisées », or another place. The modified diagnostics requirement keeps listing them in « Applications » without fixing the placement.

## Impact

- **Code:** every screen in `ui/`, `access/`, `persistence/`, `diagnostics/`, `discovery/` and `language/`, plus `ui/theme`. The activities stay; a shared screen scaffold adds the rail and hint bar. Presentation models gain section and rail state, but no domain state is duplicated.
- **Resources:** new and shortened strings in `values`, `values-fr`, `values-de`, `values-es` and `values-it`; the Figtree font and Material Symbols Rounded icons (Apache-2.0) as drawables. `NOTICE` gets their licences.
- **Docs:** `DESIGN.md` (screens, navigation, visual language) and `README.md` screenshots and descriptions.
- **No change** to the server, AIDL, adb protocol, consent storage, persistence storage or the Shizuku API.
- **Reference:** Penpot file « Tsuyu · Material 3 TV », pages 00 Design System, 01 Components, 02 Accueil, 03 Premier lancement, 04 Consentement, 05 Applications, 06 Découvrir, 07 Paramètres and 08 Aide. The written specs take precedence over static boards.
