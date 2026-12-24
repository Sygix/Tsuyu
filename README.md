<h1 align="center"><img src=".github/assets/readme-logo.png" alt="Tsuyu" width="640"></h1>

[![test](https://github.com/Sygix/Tsuyu/actions/workflows/test.yml/badge.svg)](https://github.com/Sygix/Tsuyu/actions/workflows/test.yml)
[![release](https://img.shields.io/github/v/release/Sygix/Tsuyu?include_prereleases&sort=semver)](https://github.com/Sygix/Tsuyu/releases)
[![downloads](https://img.shields.io/github/downloads/Sygix/Tsuyu/total)](https://github.com/Sygix/Tsuyu/releases)
[![license](https://img.shields.io/badge/license-AGPL--3.0--or--later-blue)](LICENSE)

**Let your TV apps do more, right from the couch.** Some Android TV apps need more access than Android normally gives them. Tsuyu lets you grant it with the remote, without a phone or a computer. You choose which apps get it.

Tsuyu supports the same API as [Shizuku](https://github.com/RikkaApps/Shizuku), so apps made for it can work on your TV too.

<p align="center">
  <img src="https://github.com/user-attachments/assets/89131bc6-a2bd-451a-87f6-5ee222c4acdd" alt="Tsuyu's home screen: a message says Tsuyu is watching over your TV, above the allowed apps and the main settings" width="100%"><br>
  <em>Home shows at a glance that everything works, and which apps have access.</em>
</p>

## Why Tsuyu

- **Set up with the remote:** a short guide shows you each step.
- **You decide:** every app has to ask, and you can take its access back at any time.
- **Ready when your TV is:** Tsuyu can start by itself each time the TV starts.
- **Apps to try:** browse a list of apps that work with Tsuyu.
- **Private:** no account, no ads, no tracking.
- **Your language:** English, French, German, Spanish or Italian.

<table>
  <tr>
    <td width="50%"><img src="https://github.com/user-attachments/assets/5cd66e41-26c5-4e4e-8bec-82b5868127f8" alt="First launch: Tsuyu shows what Android's authorization window will look like and which buttons to choose"><br><em>A guided first launch.</em></td>
    <td width="50%"><img src="https://github.com/user-attachments/assets/76cccde3-d4a1-404b-b83c-d6eb62102d97" alt="Access request: SygixOs asks for access, with four choices from Always allow to Deny"><br><em>Each app asks, you choose.</em></td>
  </tr>
  <tr>
    <td width="50%"><img src="https://github.com/user-attachments/assets/6314fc31-69fb-4c5a-93e3-0af8b8be0d88" alt="An app's page: the app is connected and always allowed, with a button to remove its access"><br><em>Check an app's access, or take it back.</em></td>
    <td width="50%"><img src="https://github.com/user-attachments/assets/7aad9566-358e-4f09-9e4e-87e64e6a64ff" alt="Discover: a list of compatible apps, with filters by category"><br><em>Find apps that work with Tsuyu.</em></td>
  </tr>
</table>

## Install

1. On your TV, open the [latest release](https://github.com/Sygix/Tsuyu/releases/latest) in a browser and download **`tsuyu-…-standalone.apk`**. You can also send the file from another device.
2. Install it, then open Tsuyu and follow the guide. Android may first ask you to allow installing apps from this source.
3. When Android asks to allow USB debugging, tick **Always allow**, then choose **Allow**.

The `standalone` file is the usual choice: it can update itself. The `store` file is the same app without built-in updates.

## Before you start

> [!IMPORTANT]
> **USB debugging must stay on** while you use Tsuyu. It also lets any device on your network ask your TV for access. Accept Android's request only when you have just started Tsuyu or renewed its authorization, and refuse any other. Do not use Tsuyu on a shared or untrusted network.

- **Only allow apps you trust.** An allowed app can do things other apps cannot, such as installing apps or changing settings.
- **Tsuyu goes online for two things only:** the lists of compatible apps and its own updates, both on GitHub.

## Will it work on my TV?

Tsuyu needs Android TV or Google TV with Android 9 or later. Not every TV allows what Tsuyu needs, even with a recent Android version.

It was tested on a TCL Google TV with Android 14, and on emulators with Android 9 to 12 and 14. [Tell us](https://github.com/Sygix/Tsuyu/issues/new/choose) whether it works on yours.

## Learn more

- **[User guide](docs/guide.md):** access, automatic startup, updates and troubleshooting.
- **[Developer guide](docs/developers.md):** Tsuyu works with the [Shizuku API](https://github.com/RikkaApps/Shizuku-API). Here is how to support it in your TV app, whether you or your coding agent writes the code.
- **[Questions](https://github.com/Sygix/Tsuyu/discussions)** and **[security](SECURITY.md)**.

## Credits and license

Tsuyu is an independent app inspired by [Shizuku](https://github.com/RikkaApps/Shizuku), [Shizuku-API](https://github.com/RikkaApps/Shizuku-API) and [Shevery](https://github.com/HmnDev-Tech/shevery). It is licensed under the [GNU AGPL v3.0 or later](LICENSE); files derived from these projects keep their own license, listed in [NOTICE](NOTICE).

Tsuyu is not affiliated with Shizuku, Google or TCL. Android TV and Google TV are trademarks of Google LLC.
