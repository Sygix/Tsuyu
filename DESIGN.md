# DESIGN.md — Tsuyu design

## Who, and in what moment
People rarely open Tsuyu: once to enable it, then only when an app asks for access or when something stops working. They do it from a couch, about 3 m from the screen, with a 5-key remote, often without knowing what ADB is.

Success means:
- the user enables Tsuyu once, understands what they allow, then forgets about it;
- when an app asks for access, they know who is asking and what it allows;
- when something breaks, the screen tells them what to do.

## Principles
- **One thing to do per screen.** The main action holds the initial focus.
- **State readable from across the room.** Running, stopped, or needs setup: clear at a glance, with no technical detail.
- **Honesty.**
  - Say what will change on the TV (debugging, access Tsuyu grants itself) before doing it, and show it afterwards.
  - Name each access by its effect, not by its technical name.
- **Never a dead end.**
  - Every error gives the likely cause and offers the next action: retry, or open the right setting.
  - Back always returns to the previous screen.
- **Nothing at rest.** No refresh or continuous animation when nothing changes; only the Home mascot makes a short gesture from time to time.

## Screens
« Accueil » leads to every section. The rail reaches the same sections from every other screen, and only consent opens outside this tree.

- **Accueil:** the state of Tsuyu with its one useful action, the allowed apps, « Découvrir plus d'applications », the tiles « Au démarrage », « Mises à jour », « Langue » and « Pause », and help. Before the first verified start, « Configurer » opens the assistant.
  - **First launch:** developer options, USB debugging, a help screen before Android's window, the start, then the optional restart with the TV. Only the steps still needed are shown and counted.
- **Applications:** « Autorisées », « Refusées » and « Autres ».
  - **App page:** its connection, its access, and refresh, remove or allow a new request.
- **Découvrir:** compatible apps, filtered by category.
  - **App page**, then its QR code.
  - **Gérer les sources**, then add a source.
- **Paramètres:** « Détails », « Au démarrage », « Pause », « Mises à jour » (GitHub build only) and « Langue ».
  - « Détails » leads to « À propos », « Au démarrage » to « Autorisation permanente ».
- **Aide:** four reminders.
  - **Dépannage:** eight problems, each with a page that explains it and links to the screen that fixes it. Help repairs nothing itself.
- **Consent:** opens over the requesting app. It shows who asks and what the access allows, then four equal choices: « Toujours autoriser » (initial focus), « Jusqu'à la fermeture de l'application », « Jusqu'à l'arrêt de Tsuyu », « Refuser ».

The exact scope of each screen is decided in OpenSpec changes.

## Remote navigation
- **Back:**
  - returns to the screen that opened the current one, on the control that opened it;
  - closes an open rail first;
  - in the first launch, returns to the previous step;
  - on Home, leaves Tsuyu; on consent, refuses.
- **Rail:**
  - on every screen except Home, with the five sections; Left at the edge of the content opens it, Right or Back closes it;
  - choosing a section resets the path to Home, then that section;
  - on consent and in the assistant it is dimmed and cannot take focus.
- **Hint bar:** on every screen except Home, it names only the keys that do something now, and where Back really goes. It never takes focus.
- **Edges:** no wrap-around and no hidden long press: every action is visible.

## Focus
- **First focus:** the screen's main action, never one that removes, stops or turns something off without confirmation.
- **Order when focus must be placed:** the control the screen asks for, the user's last place, its fallback, the main action, then the first control on screen.
- **Replacement:** when the focused control disappears, another one takes focus for the time being. The user's place is kept, and focus goes back to it if it returns before the user moves or presses OK.
- **`returns = false`:** given to every control that removes, stops or turns something off. Once it has disappeared, focus never comes back to it by itself; the user has to move there.
- **Nothing to focus:** focus rests on the content without a mark, and the rail stays closed: it opens only with Left. Back and scrolling still work. When controls appear, focus follows the order above, unless the user has opened the rail.
- **A press counts only where it started:** a key pressed on one control and released on another does nothing. Consent also ignores a key that was already down when the request appeared.
- **Look:** a white outline outside the shape and a soft shadow. Size and colour do not change. A button without a background has no outline or shadow: its label turns white and is underlined.

## Visual language
- **Reference:** Google Material 3 Expressive for TV, dark only, laid out in the Penpot file « Tsuyu · Material 3 TV ». The written specs take precedence over the boards.
- **Values:** every colour, text size, shape and duration lives in `ui/theme`, never in a screen. Components are defined there once, with variants.
- **Surfaces:** background `#10161E`, then `#1A2430`, `#243140` and `#2E3D4F`; text `#E6EDF5`, secondary text `#AEBBCB`.
- **Colour families:** each has an accent, a container and their text colours.

  | Family | Accent | Used for |
  | --- | --- | --- |
  | Primary | `#A8D5FF` | « Mises à jour », current section, main actions |
  | Sun | `#F2D06B` | « Au démarrage » |
  | Mint | `#7EE0C3` | « Langue », everything works |
  | Lilac | `#CDB8FF` | « Pause », selected filter |
  | Peach | `#FFB68F` | « Découvrir » |
  | Night | `#9A9EE0` | Tsuyu is paused |
  | Neutral | `#2E3D4F` | « Détails », stopped |

  App avatars take primary, peach, sun, lilac or mint from the app itself; there, the colour says nothing about its state. Illustrations use the families as decoration only.
- **State colours:** separate from the families.
  - **Error** (`#FF6B6B`): an action failed, or Tsuyu cannot work until it is fixed.
  - **Sun:** unconfirmed, in progress or worth attention while Tsuyu still works.
  - The same state has the same colour everywhere, and is always written in words.
  - Error colours only the failing line, icon or badge, never a whole card.
- **Typography:** Figtree, bundled with the app. Sizes assume a 960 × 540 dp screen.

  | Role | Size | Weight |
  | --- | --- | --- |
  | Display | 32 sp | bold |
  | Headline | 28 sp | semibold |
  | Title L, Title M | 22 sp, 18 sp | semibold |
  | Body, Label L | 16 sp | medium |
  | Label M | 16 sp | regular |
  | Supporting | 12 sp | regular, only for aids such as the hint bar |

  Blocks grow with their text and the screen scrolls; text is never cut or shrunk.
- **Safe area:** 48 dp on the sides, 27 dp at the top and bottom.
- **Motion:** focus 150 ms, state 300 ms, screens 250 ms. It never delays a key and follows the system animation scale.
- **Mascot:** a rain-drop ghost holding a D-pad. Large on Home, small at the top of the rail, centred in empty states and confirmations. Never stretched, recoloured or used as a button. It is also the launcher icon, the TV banner and the README logo.

## Copy
- **Tone:** same short, direct tone as SygixOs in English, French, German, Spanish and Italian; system language by default with English as fallback.
- **Sentences:** short, with action verbs on buttons.
- **Problems:** what happened and what the user can do, in one or two sentences. A problem is never presented as a choice made by Tsuyu, and reinstalling is never the advice.
- **Technical terms:** ADB, shell, keys, files and error codes appear only under « Détails ».
