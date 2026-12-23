<h1 align="center"><img src=".github/assets/readme-logo.png" alt="Tsuyu" width="640"></h1>

[![test](https://github.com/Sygix/Tsuyu/actions/workflows/test.yml/badge.svg)](https://github.com/Sygix/Tsuyu/actions/workflows/test.yml)
[![release](https://img.shields.io/github/v/release/Sygix/Tsuyu?include_prereleases&sort=semver)](https://github.com/Sygix/Tsuyu/releases)
[![downloads](https://img.shields.io/github/downloads/Sygix/Tsuyu/total)](https://github.com/Sygix/Tsuyu/releases)
[![license](https://img.shields.io/badge/license-AGPL--3.0--or--later-blue)](LICENSE)

**Shizuku-compatible privileged access, built for Android TV.** Tsuyu brings the [Shizuku API](https://github.com/RikkaApps/Shizuku-API) to the TV, so compatible apps can use privileged Android capabilities without a phone or computer. Everything is designed for the television screen and its remote.

## Features

- **Made for Android TV** — a clear, remote-friendly flow, readable from the couch and navigable with the D-pad.
- **Five languages** — English, French, German, Spanish and Italian. Follow the TV language automatically or choose a language from Home, even before setup.
- **Start on the TV itself** — uses the TV's local ADB service to start Tsuyu with shell-level access. No phone, computer or wireless pairing flow required.
- **Shizuku API compatibility** — delivers the binder to compatible apps and supports their existing Shizuku API calls.
- **Consent you control** — review each app's request, allow or refuse it, revoke access later, or let a refused app ask again, in « Applications », under « Autorisées », « Refusées » and « Autres ». A refused app cannot reopen the request until you allow it to ask again.
- **Connection status** — each app's page shows whether Tsuyu contacted it, whether the app or its shared group connected, and what access it has. The list follows installs and uninstalls by itself. Checking runs locally, leaves access unchanged, and cannot confirm that a client's features work.
- **Designed to survive reboots and updates** — prepare automatic startup so Tsuyu resumes after the TV restarts or after one of its own updates.
- **Updates from the TV** — in the GitHub build, check the published releases, install a verified update in one press, or turn on silent automatic updates (off by default). Store builds are updated by their store.
- **Discover** — browse compatible apps from official and community sources, keep the lists offline, and open an app's page on the TV or scan its QR code.
- **No account or telemetry** — in both builds, Discover requests public lists from GitHub when needed. The GitHub build also checks this repository's public releases for updates.

## Getting started

Tsuyu's installation minimum is Android 9 (API 28). A usable local legacy ADB endpoint and firmware that delivers startup events are still required; the Android version alone does not establish device compatibility. Tsuyu is tested on a TCL Google TV running Android 14. If it fails, or works, on another TV, please [open an issue](https://github.com/Sygix/Tsuyu/issues/new/choose) with the brand, model and Android version. Below Android 14, the on-device debugging authorization prompt has not been exercised even on an emulator, and boot restart only on an Android 9 emulator through a proxied ADB endpoint; the service and client contracts were verified on Android 9 to 12 emulators (see `openspec/changes/android9-compatibility/verification.md`, later archived under `openspec/changes/archive/`).

1. Download Tsuyu from [Releases](https://github.com/Sygix/Tsuyu/releases).
2. Open Tsuyu and follow its assistant. It leads you to developer options and USB debugging, and skips what is already enabled.
3. Approve the Android debugging prompt, selecting **Always allow**. If you cannot see it, choose **Show the window**: it may be behind Tsuyu.
4. Once Tsuyu is ready, choose whether it should start every time the TV starts. You can change this later.

Keep USB debugging enabled while using Tsuyu. Disabling it can stop the service; enable it again and start Tsuyu to recover.

While USB debugging is on, the TV accepts ADB connection attempts from any device on your network, and any of them can make the authorization prompt appear. Approve the prompt only right after starting Tsuyu or renewing its authorization, refuse any prompt you did not trigger, and do not use Tsuyu on shared or untrusted networks.

With automatic startup enabled, Tsuyu periodically reconnects with its own ADB key to refresh that key's authorization. It does not change the global expiry policy or other keys, run shell commands during refresh, or open a new authorization prompt in the background. Android schedules the refresh roughly every twelve hours; prolonged power-off or background-work restrictions can still let the authorization expire. In that case, open « Paramètres » › « Au démarrage » and choose « Renouveler l'autorisation » to approve the system prompt without restarting the service. An automatic startup waiting for authorization can be cancelled from Home or the startup repair screen, then retried without restarting the app.

« Désactiver » on the same screen stops the restart after reboots and the authorization refresh without stopping the running service.

To disconnect connected apps, choose « Pause » on Home or in « Paramètres » and confirm with « Arrêter Tsuyu ». Tsuyu stays stopped across TV reboots and app updates, and background authorization refresh is paused. Your automatic-start preference, USB debugging settings and app access decisions are preserved. Choose « Reprendre » on Home when you want to use Tsuyu again; Android may ask you to authorize debugging again if the key expired.

## Home

Home answers three questions at a glance:

- **Is Tsuyu working?** The large panel states what Tsuyu is doing and offers the one useful action, such as « Démarrer », « Reprendre » or « Réparer ». It offers a second one only while the TV waits for your authorization. If automatic startup failed, it says so; a successful manual start clears that failure.
- **Which apps have access?** Up to three allowed apps, each with the duration of its access. « Tout voir » opens the full list, and the banner below opens the compatible apps.
- **How is it set up?** Tiles show automatic startup, updates (GitHub build only), language and pause as text. « Tous les paramètres » opens the rest.

After a storage problem, a short message at the top says which settings were lost. It disappears once you have seen it and left Home.

## Language

Tsuyu follows the TV's system languages by default, using the first supported language or English if none is supported. Open « Langue » on Home or in « Paramètres » to choose **System language** or a specific language. Changes apply immediately to Tsuyu's screens, including app access requests, without changing the TV's language or the running service. On Android 9–12 Tsuyu saves the choice privately; on Android 13 and later it uses Android's app-language setting, migrating an older Tsuyu choice once without replacing a newer platform choice. The choice survives app restarts and updates. Selecting **System language** restores automatic language selection.

## Opening Tsuyu from another app

An app can open Tsuyu to help the user set it up. Launch `fr.sygix.tsuyu.MainActivity` explicitly, without `FLAG_ACTIVITY_NEW_TASK`. On Android 14 and later, pass `ActivityOptions.makeBasic().setShareIdentityEnabled(true)`: once the service runs and the restart preparation has a result, Tsuyu shows « Revenir à <app> » to return to it. Without a shared identity, or on Android 9–13, the user returns with normal Back navigation; Tsuyu does not infer a caller name from extras or the referrer.

## Find compatible apps

Open « Découvrir plus d'applications » from Home, or « Découvrir » from the menu, even if the Tsuyu service is stopped. The [official catalog](https://github.com/Sygix/Tsuyu-compatible-apps) lists apps verified with Tsuyu. Filter the list by category, or choose **Manage sources** to refresh each source and to add or remove community sources. An app’s page describes what it does and names its source and the site it opens. From there, open the official page or show its QR code. Tsuyu opens the page only once its source and site were shown on screen.

Tsuyu requests `apps.json` through GitHub's public API only for a new or uncached source, or when you refresh it. If GitHub asks to wait, reopening Discover within the hour sends no new request; **Try again** still does. The request names the repository and does not include installed apps or access decisions. Tsuyu keeps the last valid list and its date for each source so you can browse offline.

## Help and troubleshooting

**Help**, in the menu, recalls the setup in four steps. **Troubleshooting** lists the problems you may see on Home, explains each one, and leads to the TV settings, Home or the apps. These pages repair nothing by themselves.

## Builds and stores

Tsuyu comes in two builds of the same app, with the same package and signing certificate:

- **GitHub build** (`tsuyu-X.Y.Z-standalone.apk` on [Releases](https://github.com/Sygix/Tsuyu/releases)): includes the in-app updater described below. If you are updating from 0.4.0 or earlier, [0.5.0](https://github.com/Sygix/Tsuyu/releases/tag/v0.5.0) is the bridge to later releases for the in-app updater.
- **Store build** (Google Play and F-Droid): identical except that it contains no updater; the store installs updates. Turn on « Au démarrage » so the service comes back by itself after a store update.

Switching between them keeps your configuration, authorizations and language, but only to a later version: Android refuses a same-version or older replacement. Google Play may replace an installation made from the GitHub APK with its own build when it publishes a later version. To return to the GitHub build, install a later standalone APK. After any replacement that the GitHub build's updater did not perform itself (a store update, or a manually installed APK), automatic updates are turned off until you enable them again; the app shows no notice for this.

## Updates

The GitHub build reads the public releases of this repository, verifies the downloaded APK (size, SHA-256, package, version and signing certificate) and installs it through its own service, without any dialog. Installation requires the service running and « Au démarrage » prepared. If an update fails, the screen keeps the offered version and says why in one line. If Android has already accepted the installation when you stop Tsuyu, the update can finish and Tsuyu stays paused. Otherwise, when automatic startup is permitted, Tsuyu restarts after the update and apps reconnect with their access preserved. Prereleases are only offered when « Versions de test » is on.

## Core capabilities

- **Local startup** — start a shell-uid service through the TV's own ADB daemon, with a one-time system authorization.
- **Shizuku API** — binder delivery, app permission requests, access management, revocation and refusal reset. A shared-UID group is authorized, revoked or reset as a whole, and revoking access stops its privileged processes immediately.
  When an app requests access, choose whether to allow it until its last client connection ends, until Tsuyu stops, or permanently. Leaving the app screen can leave it connected in the background. « Applications » shows each grant's duration, and the app's page lets you remove it at any time.
- **Remote-first interface** — service status, setup guidance and permission screens designed for TV navigation.
- **Boot persistence** — opt-in setup for automatic startup after a reboot, with status and recovery guidance.

## Credits

Tsuyu is an independent rewrite for Android TV, inspired by [Shizuku](https://github.com/RikkaApps/Shizuku), [Shizuku-API](https://github.com/RikkaApps/Shizuku-API) and [Shevery](https://github.com/HmnDev-Tech/shevery). See [NOTICE](NOTICE) for source and license details.

> Tsuyu is not affiliated with Shizuku, Google or TCL. Android TV and Google TV are trademarks of Google LLC.

## License

Tsuyu is licensed under the [GNU Affero General Public License v3.0 or later](LICENSE). Files derived from Shizuku or Shevery keep their Apache-2.0 license, and code derived from Shizuku-API keeps its MIT license, as stated in each file header and in [NOTICE](NOTICE).
