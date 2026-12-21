# Tasks

All boxes are implementation work, not work done by the specification PR. Each group ends with a working, releasable app: screens not yet migrated keep their current look and behavior. Compose navigation tests run at `@Config(qualifiers = "w960dp-h540dp-xhdpi")`. Board codes refer to the Penpot file « Tsuyu · Material 3 TV ».

## 1. Device check and references

- [ ] 1.1 Before any code, open the Android « Autoriser le débogage USB ? » dialog on the TCL Google TV running Android 14 with an unknown key and record (as text, no personal data) the position of « Toujours autoriser » and « Autoriser » and which control has initial focus. Done when the result is written in the PR description and the SETUP help diagram matches it.
- [ ] 1.2 Refresh every board code cited in proposal.md, design.md and the specs against the mockup once its edits are finished. Done when each cited code names an existing board with the described content, or the documents are updated in the same PR.

## 2. Theme tokens and components

- [ ] 2.1 Replace `ui/theme` colours, gradients, shapes, radii, spacing and type roles with the tokens of design.md §1, bundling the Figtree font per the answer to open question 2. Done when no colour or text-size literal remains outside `ui/theme` (checked by `grep` in the PR), JUnit tests assert the role values against DS.1 and DS.3, a test asserts no body text style is below the binding minimum, and existing screens still pass their navigation tests.
- [ ] 2.2 Implement `Modifier.tsuyuFocus` (white outline plus shadow, no scale) and switch existing screens to it. Done when a Compose test shows a focused element's bounds equal its resting bounds and only one element carries the outline.
- [ ] 2.3 Implement the Penpot components listed in design.md §3, plus `ActionGrid` and `HeroButton`, with stable `testTag`s and Material Symbols Rounded vector drawables. Done when Compose tests cover resting, focused and unavailable states, the grid's spatial navigation without wrap, and that the `Error` tone is refused for cards and heroes and its container text uses `#FFDAD6`; `NOTICE` lists Figtree (OFL-1.1) and Material Symbols (Apache-2.0); every new Kotlin file has the AGPL header.

## 3. Section scaffold, rail and hint bar

- [ ] 3.1 Implement `SectionScaffold`, `RailState` and the hint bar per design.md §4, and the five rail destinations with clear-top intents. Done when Compose tests cover entering the rail with Left, up/down without wrap, center opening a section, Right and Back restoring content focus, the dimmed rail refusing focus, the hint bar contents for content, rail and dimmed modes, and focus on the active rail entry when content has nothing focusable; a Robolectric test shows Back from each section top returns to Home in one press.

## 4. Home hub

- [ ] 4.1 Rebuild Home per the "Home hub" requirement and HOME.1–HOME.16: status hero with one action, help button, up to three authorized groups, discovery banner, quick tiles, no rail or hint bar. Done when `NavigationTest` covers initial focus for each hero state, the fallback to the first app card or banner, spatial moves without wrap, focus restoration per block on return, the store build without « Mises à jour », and Back exiting; `HomeViewModel` tests cover tile states and access labels from real decisions.
- [ ] 4.2 Move the stop action to the « Pause » tile with the existing confirmation of `manual-service-stop`, and the paused hero to the night tone. Done when existing manual-stop tests pass unchanged and a Compose test shows « Laisser actif » focused in the confirmation and focus back on the « Pause » tile after Back.
- [ ] 4.3 Add or shorten the Home strings in the five languages. Done when a resource test finds every new key in `values`, `values-fr`, `values-de`, `values-es` and `values-it`, and README describes the new Home.

## 5. Applications

- [ ] 5.1 Turn the access list into the « Applications » section with « Autorisées » and « Refusées » tabs and per-app detail pages (APP.1–APP.15), embedding the « Connexion » card from the diagnostics presentation and placing undecided detected apps per the answer to open question 5. Done when `AccessNavigationTest` and `DiagnosticsNavigationTest` cover first-row focus, tab navigation, detail focus on « Actualiser l'état », « Retirer l'accès » never focused by default, removal fallback next/previous/rail, « Terminer le retrait », « Autoriser à nouveau », the stopped-service state and Back to the « Applications autorisées » block; the separate diagnostics entry no longer exists.
- [ ] 5.2 Add the Applications strings in five languages. Done when the resource test passes and README's access section matches the new screens.

## 6. Découvrir

- [ ] 6.1 Add the category filter chips and move refresh to « Gérer les sources » (DISC.1–DISC.13). Done when `DiscoveryViewModel` tests show filtering without refetch and counts per category, and `DiscoveryNavigationTest` covers chip navigation, the empty category, keeping the chip after returning from details, « Toutes » on reopen, QR and open-page focus rules and Left into the rail.
- [ ] 6.2 Add the Découvrir strings in five languages, leaving catalog summaries as published. Done when the resource test passes.

## 7. Paramètres

- [ ] 7.1 Add the « Paramètres » overview (SET.1) with tiles « Détails », « Au démarrage », « Pause », « Mises à jour » (standalone only) and « Langue », and move details, persistence, expiry, updates and language under it (SET.3–SET.30). Done when `PersistenceNavigationTest`, `SettingsNavigationTest` and `LanguageNavigationTest` cover initial focus per screen, « Désactiver » never focused by default, « Renouveler l'autorisation » first when required, the update screen's QR code and « Dernière vérification » present and unfocusable, toggle tiles keeping focus, Back to the initiating tile, and the store build without the updates tile.
- [ ] 7.2 Add the Paramètres strings in five languages. Done when the resource test passes and README's settings and updates sections match.

## 8. Aide and Dépannage

- [ ] 8.1 Build « Aide » and the « Dépannage » list and pages (AIDE.1–AIDE.11) over the existing failure kinds and recovery actions. Done when a navigation test covers focus on « Dépannage », list order without wrap, each page focusing its existing fix action, Back to the list with the problem focused, and no new recovery operation in the diff.
- [ ] 8.2 Add the Aide strings in five languages. Done when the resource test passes.

## 9. First launch

- [ ] 9.1 Rebuild guided setup as the first-launch assistant (SETUP.1–SETUP.10): numbered steps on the scaffold with a dimmed rail, the help screen before the Android dialog, and the optional restart-at-boot step after the verified start. Done when `NavigationTest` covers each step's initial focus, skipped steps, refusal and cancel, settings-unavailable and deadline states, Back through the steps to Home with « Configurer » focused, and that no persistence mutation runs before « Activer »; a resource test shows no first-launch string uses « restaurer »; the local-network debugging explanation is still shown.
- [ ] 9.2 Add the first-launch strings in five languages. Done when the resource test passes and README's setup section matches.

## 10. Consent

- [ ] 10.1 Replace the consent screen and the duration step with the four-choice grid (CONS.1–CONS.7) and a dimmed rail. Done when `AccessNavigationTest` covers « Toujours autoriser » initial focus, movement only within the four tiles, each choice's recorded result, Back refusing, expired and unverifiable requests with « Fermer » focused, and no remaining duration screen; `AccessViewModelTest` maps each tile to the existing consent transport value.
- [ ] 10.2 Add the consent strings in five languages. Done when the resource test passes.

## 11. Documentation and integration

- [ ] 11.1 Update `DESIGN.md` (screens, navigation tree, rail and hint bar, focus treatment, palette families, typography, error-colour rule). Done when it names no rule that contradicts the specs of this change.
- [ ] 11.2 Run `openspec validate --all --strict`, the OpenSpec verify workflow and `./gradlew test`, and check `git ls-files '*.kt' '*.kts' '*.java' '*.aidl' | xargs grep -L 'SPDX-License-Identifier'` is empty. Done when all pass and results are in the PR.
- [ ] 11.3 Build with `./gradlew assembleRelease` and validate on a TCL Google TV running Android 14: first launch from a fresh install, consent from the Shizuku-API demo app (each of the four choices, Back), Applications with revoke and reset, Découvrir filters and QR, Paramètres screens, Aide, rail and hint bar on every sub-screen, focus restoration after Android settings, reduced motion, and legibility at 3 m. Done when sanitized captures per screen family and remaining gaps are in the PR.
- [ ] 11.4 With the Shizuku-API demo app on the TV, verify `requestPermission` callbacks for the four choices, `checkSelfPermission()` after revoke and after a service restart for temporary grants. Done when the observed results match `client-access` and are recorded in the PR.

## Workflow follow-up

- Obtain approval of this specification and answers to its open questions before implementation.
- Archive `manual-service-stop`, `temporary-client-access`, `client-connection-diagnostics` and `multi-store-distribution` first; after this change is merged and validated on the TV, run `openspec archive material3-tv-redesign` and `openspec validate --all --strict`.
