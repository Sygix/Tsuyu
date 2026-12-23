# Tasks

All boxes are implementation work, not work done by the specification PR. Each group ends with a working app. The redesign ships in one release, after the last group: no version is published from main in between, and an urgent fix starts from the last released tag. Compose tests run at `@Config(qualifiers = "w960dp-h540dp-xhdpi")`. Board codes refer to the Penpot file « Tsuyu · Material 3 TV ».

**Bridge until the Home hub lands (group 7):** the current Home keeps its action column, and each of its entries opens the matching host destination as soon as that destination exists. Screens not yet migrated keep their current look and behavior.

## 0. Prerequisites

- [x] 0.1 The `code-refactor`, `standard-libraries`, `damaged-storage`, `damaged-adb-key` and `manual-service-stop` changes are merged, archived and released in v0.8.1, with main green.
- [ ] 0.2 On the Android 14 TV emulator, the owner-approved substitute for the reference TV, open the Android « Autoriser le débogage USB ? » dialog with an unknown key. Record the position of « Toujours autoriser » and « Autoriser » and which control has initial focus. The help text names no position. Done when the result is in a PR. The TCL dialog stays unverified.
- [ ] 0.3 Refresh every board code cited in proposal.md, design.md and the specs against the finished mockup. Done when each cited code names an existing board with the described content, or the documents are updated in the same PR.
- [ ] 0.4 On the Android 14 TV emulator, check that a receiver registered by the app gets the package broadcasts when another app is installed, updated and uninstalled. Done when the result is in a PR.

## 1. Theme tokens and components

- [ ] 1.1 Put the tokens of design.md §1 in `ui/theme` and bundle Figtree with its OFL text in `NOTICE`. Done when:
  - a `grep` in the PR shows no colour or text-size literal outside `ui/theme`;
  - unit tests assert role values against DS.1 and DS.3;
  - a test asserts that only the Supporting style is below 16 sp and that it is at least 12 sp, and a `grep` in the PR shows it only in secondary aids;
  - a pure test maps each state to its status colour;
  - existing screens still pass their tests.
- [ ] 1.2 Implement `tsuyuFocus` and extend `FocusPolicy.neighbour` as design.md §2 states. Done when:
  - a component test shows that a focused element's bounds and colours equal its resting ones and that only one element carries the outline;
  - pure tests cover the next row → previous row → active chip → rail fallback, a static list without `before`, and an unknown key against a known key with no neighbour left.
- [ ] 1.3 Implement the components of design.md §3 on the tv-material bases listed there, with Material Symbols vector drawables. Done when:
  - component tests cover resting, focused and unavailable states of each `ActionButton` variant and `ActionTile`, and the grid's spatial navigation without wrap;
  - tests show that `StatusHero` refuses the `Error` tone, that `StatusLine` colours only its line, and that `QrImage` encodes off the main thread;
  - `NOTICE` lists Material Symbols (Apache-2.0);
  - every new Kotlin file has the AGPL header.
- [ ] 1.4 Add the motion tokens of design.md §9 and use them for the focus outline and the status transitions. Done when:
  - a `grep` in the PR shows no duration or easing literal outside `ui/theme`;
  - a component test shows that focus moves on the same key press while the outline is still fading;
  - a test with the animator scale at 0 shows the final state in the first frame.

## 2. Language

- [ ] 2.1 Measure AppCompat before adopting it: build both release variants before and after adding the dependency, its theme on the activities, its storage service and one `setApplicationLocales` call. Done when the four APK sizes are in the PR and neither variant grows by more than 0.5 MB. Otherwise skip 2.2 and keep the current language code; in the same PR, restore the current text of the scenario « Language persistence fails or times out », drop the scenario on earlier versions and update proposal.md and design.md.
- [ ] 2.2 Replace the language gateway, store, write barrier and `LocalizedActivity` with AppCompat per-app languages, and migrate the old store as design.md §10 states. Done when:
  - tests cover the migration on API 28 and API 34: a choice carried over, no choice, a choice already handed to the platform, a newer platform choice, an unreadable or late old store, and the old store kept until the choice reads back as applied;
  - on an API 28 and a recent emulator, a language chosen in v0.8.0 is still used after the update and after a reboot;
  - no screen shows a loading state for the language;
  - `grep` finds none of the replaced classes nor the strings `language_uncertain` and `language_error`.

## 3. Scaffold, host and back stack

- [ ] 3.1 Implement `TsuyuScaffold` with `Chrome.None`, `Full` and `Dimmed`, the rail and the hint bar. Done when scaffold tests cover:
  - Left entering the rail, up/down without wrap and center choosing a section;
  - Right and Back closing the rail with content focus restored;
  - dimmed chrome refusing focus and hiding « Menu »;
  - hint-bar contents for content, rail and dimmed modes;
  - content taller than the screen, with the longest translation: blocks grow without overlap, scroll with the remote, and the rail and hint bar stay in place;
  - focus on the active rail entry when the content has nothing focusable.
- [ ] 3.2 Implement the host activity with Navigation 3 and `TsuyuBackStack` (open with the opener's focus key, back with restore, rail reset to Home → section, finish on Home). Done when:
  - a pure `TsuyuBackStackTest` covers each rule, including a detail opened from a Home card returning to that card;
  - a host test shows Back from a section top lands on Home in one press;
  - a host test shows that leaving and reopening a destination creates a new ViewModel with its own I/O, that recreation keeps the current one, and that the path survives a restored process;
  - only closing, Android settings and the diagnostics result remain one-shot events;
  - the PR states the APK size added by Navigation 3;
  - the current Home opens host destinations under the bridge;
  - a host test shows that a key press during a screen transition acts at once, and that screens and rail change without animation when the animator scale is 0.

## 4. Applications

- [ ] 4.1 Build « Applications » with the « Autorisées », « Refusées » and « Autres » chips and a detail page per access group, fed by one diagnostics snapshot. Done when presenter tests and `ApplicationsScreenTest` cover:
  - row and notice states, including « Accès non transmis », « Accès temporaire terminé » and « Retrait incomplet »;
  - the initial focus of the list and of each detail kind;
  - « Retirer l'accès » never focused by default, and the detail closing to the list after a revoke;
  - the next → previous → chip → rail fallback;
  - « Permettre une nouvelle demande » and « Terminer le retrait »;
  - the stopped-service and timeout states;
  - a test showing that opening several detail pages, from the list or from Home, runs a single snapshot;
  - the same status colour for a group in the list and on its page;
  - an install, an update and an uninstall followed without « Actualiser l'état », with no loading state, focus kept on the same app when rows move, the next → previous → chip → rail fallback when the focused app is gone, and a detail page closed when its app is gone;
  - several package changes in a row merged, and no receiver left once « Applications » is closed.
- [ ] 4.3 An app reinstalled with another signing key is not shown with its former access: it appears as undecided, as the server treats it. Done when a presenter or snapshot test covers it.
- [ ] 4.2 Add the Applications strings in five languages. Done when a resource test finds every new key in `values`, `values-fr`, `values-de`, `values-es` and `values-it`, and README's access section matches.

## 5. Découvrir, Paramètres and Aide

- [ ] 5.1 Build « Découvrir » with filter chips, retry on empty or unavailable lists, and refresh in « Gérer les sources ». Done when:
  - presenter tests show filtering without refetch and counts per category;
  - both `DiscoveryIdentityTest` tests are ported to the new details page and pass, with a third one where the identity is taller than the visible area and « Ouvrir la page officielle » opens once it was scrolled through;
  - `DiscoveryScreenTest` covers chip navigation, an empty category, keeping the chip after details, « Toutes » on reopen, « Réessayer », QR and open-page focus, and Left into the rail.
- [ ] 5.2 Build « Paramètres » with its overview, « Détails », « Au démarrage », expiry, « Mises à jour » (standalone only) and « Langue ». Done when presenter tests and `<Screen>ScreenTest`s cover:
  - the initial focus of each screen, with « Au démarrage » focusing renewal, « Activer » or the expiry entry, and « Désactiver » never focused;
  - the QR code of the offered version and « Dernière vérification » present and not focusable;
  - the failure reason next to the offer for a cut connection and for GitHub asking to wait, cleared by a new attempt, with « Mettre à jour vers X » still focused;
  - toggle tiles keeping focus;
  - the « À propos » card in each state of « Détails »: main action focused first, the QR code encoding `https://github.com/Sygix`, and Back to « Afficher le QR code »;
  - « Pause » while running, paused and stopped;
  - Back to the opener, Home tile or overview;
  - the store build without the updates tile.
- [ ] 5.3 Build « Aide » and « Dépannage » with its eight entries. Done when:
  - the page « La TV ne reconnaît plus Tsuyu » explains the new authorization request;
  - `HelpScreenTest` covers focus on « Dépannage », list order without wrap, each page's link target and Back to the list with the problem focused;
  - the diff adds no recovery operation.
- [ ] 5.4 Add these strings in five languages. Done when the resource test passes and README's discovery, settings and update sections match.

## 6. First launch

- [ ] 6.1 Rebuild guided setup as the assistant on `Chrome.Dimmed`. Done when presenter tests and `SetupScreenTest` cover:
  - each step's initial focus;
  - skipped steps, skipped on Back too, and the step counter counting only shown steps;
  - the help screen shown only before the first recorded authentication;
  - Back during the dialog wait cancelling, Back after the service runs opening Home, and Back held during preparation;
  - the « Android asks again » sentence only when a successful authentication is already recorded;
  - refusal and cancel, settings unavailable and deadline;
  - the final step's « Aller à l'accueil » or « Revenir à <label> »;
  - no persistence mutation before « Activer ».

  The resource test shows that no first-launch key holds « restaurer » or its translation, and the local-network debugging explanation is still shown.
- [ ] 6.3 After a reboot, an Android authorization dialog that was never answered can stay behind Tsuyu, and « Réessayer » shows nothing. While the start waits for the dialog, say that Android's request may be behind Tsuyu and that Back shows it, or bring it back if a simple means exists. Done when a presenter test covers the text and the emulator run reproduces the case.
- [ ] 6.2 Add the first-launch strings in five languages. Done when the resource test passes and README's setup section matches.

## 7. Home hub

- [ ] 7.1 Replace the bridge Home with the hub (HOME.1–HOME.23). Done when presenter tests cover:
  - every hero state of the "Home hub" requirement and its single action, plus the two actions during the dialog wait;
  - the notices and their order in the header, one at a time and never focused;
  - « Android asks again » with and without an earlier authorization or start;
  - each lost setting and several at once;
  - the authorization-required focus;
  - with the service running and no hero action, initial focus on the first app card, or on the « Découvrir plus d'applications » banner when no app card is shown, with and without a lost-setting notice;
  - the apps block with zero groups, stopped or paused service and lookup timeout;
  - caller return on Android 14+ and its absence on Android 9–13.

  `HomeScreenTest` covers spatial navigation without wrap, focus restoration per block, « Tout voir », « Tous les paramètres », the store build without « Mises à jour » and Back leaving the app.
- [ ] 7.2 Animate the hero mascot per design.md §9. Done when tests with a controlled clock show one reaction per pause, resume and verified start, a gesture only after the idle delay, no frame requested between gestures, and no gesture while Home is not resumed, while Tsuyu is paused or when the animator scale is 0.
- [ ] 7.3 Record a lost setting as design.md §11 states. Done when:
  - a test per store writes an undecodable file and reads back an empty content with its marker, still granting nothing and starting nothing;
  - tests show the notice kept until Home was displayed, including after a restart, kept on activity recreation, and gone once Home was left;
  - a failed or late marker write blocks nothing.
- [ ] 7.4 Add the Home strings in five languages. Done when the resource test passes and README describes the new Home.

## 8. Consent

- [ ] 8.1 Replace the consent screen and its duration step with the four-choice grid on `Chrome.Dimmed`. Done when:
  - `ConsentScreenTest` covers « Toujours autoriser » initial focus, focus staying in the four tiles, Back refusing, expired and unverifiable requests with « Fermer » focused, and a center key-down before display granting nothing;
  - a presenter test maps each tile to the existing consent transport value.
- [ ] 8.2 Add the consent strings in five languages. Done when the resource test passes.

## 9. Cleanup and integration

- [ ] 9.1 Delete the old presentation types (global action enum, generic control and screen types, access and diagnostic control types), the five section activities and their manifest entries, unused strings in all five languages and the old layout tests, and switch `scripts/check-artifacts.sh` to the updater's dex marker. Done when:
  - `grep` finds none of those type, activity or string names;
  - lint reports no unused resource;
  - `scripts/check-artifacts.sh` passes on both variants.
- [ ] 9.2 Update `DESIGN.md` (screens, navigation tree, Back rule, rail and hint bar, focus, colour families, typography, error-role rule). Done when it states no rule that contradicts this change's specs.
- [ ] 9.3 Run `./gradlew test lint assembleRelease bundleStoreRelease`, `scripts/check-artifacts.sh`, `openspec validate --all --strict` and the OpenSpec verify workflow, and check that `git ls-files '*.kt' '*.kts' '*.java' '*.aidl' | xargs grep -L 'SPDX-License-Identifier'` is empty. Done when all pass and the results are in the PR.
- [ ] 9.4 Check every problem message in the five languages. Done when a review of the strings, listed in the PR, finds no key, file, error code or network term outside « Détails », no advice to reinstall Tsuyu, and no lost setting worded as Tsuyu's choice.
- [ ] 9.5 Validate an `assembleRelease` build on the TV emulator, the owner-approved substitute for the reference TV: Android 14 for every journey, Android 9 for the update from v0.8.1, the language, a reboot and the in-app update. Legibility from the couch and the TCL dialog stay unverified and are named in the PR.
  - Journeys: first launch from a fresh install; consent from the Shizuku-API demo app (each of the four choices, then Back); Applications with revoke and reset, and with an app installed then uninstalled while the list is open; Découvrir filters and QR; every Paramètres screen; Aide; rail and hint bar on every non-Home screen; focus restored after Android settings; transitions smooth while holding a direction; mascot reactions and idle gesture; reduced motion.
  - Legibility: text that must be read at least 16 sp and secondary aids at least 12 sp, and the overall size judged from the couch, first on the screens of group 4 and again on the finished app.

  Done when sanitized captures per screen family and any remaining gaps are in the PR.
- [ ] 9.6 With the Shizuku-API demo app on the TV, verify:
  - the `requestPermission` callbacks for the four choices;
  - `checkSelfPermission()` after a revoke;
  - temporary grants after a service restart.

  Done when the observed results match `client-access` and are recorded in the PR.
- [ ] 9.8 `release.yml` publishes through its own environment, so a wait timer can hold the publication after the signed files are built and checked, and the release text comes from a file of the repository. Done when a trial shows the wait without publishing anything.
- [ ] 9.7 After the emulator validation, run `openspec archive material3-tv-redesign`. Done when `openspec validate --all --strict` passes on main.
