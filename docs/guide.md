# Tsuyu user guide

[Home](#home) · [Access](#access) · [Automatic startup](#automatic-startup) · [Pause](#pause) · [Updates](#updates) · [Discover](#discover) · [Language](#language) · [Troubleshooting](#troubleshooting) · [Compatibility](#compatibility)

## Home

- **The large panel** says what Tsuyu is doing and offers the one useful action, such as **Start**, **Resume** or **Repair**.
- **Allowed apps** shows up to three apps. **See all** opens the full list.
- **Discover more apps** opens the list of compatible apps.
- **The tiles** show automatic startup, updates, language and pause. **All settings** opens the rest.

On every other screen, press Left to open the menu: Home, Apps, Discover, Settings and Help. The line at the bottom says what each key does.

If a problem erased some of your settings, a message at the top of Home says which ones.

## Access

When an app asks for access, choose one of the following:

| Choice | How long it lasts |
| --- | --- |
| **Always allow** | Until you remove it, even after the TV restarts |
| **Until the app closes** | Until the app has really stopped. Going back to the TV's home screen can leave it running in the background |
| **Until Tsuyu stops** | Until Tsuyu is paused, updated or restarted, or the TV restarts |
| **Deny** | Until you allow the app to ask again |

Pressing Back gives no access, and the app can ask again later. The same happens if you do not answer within two minutes.

Under **Apps**, apps are sorted into **Allowed**, **Denied** and **Others**. **Others** lists compatible apps that have not asked yet. An app's page shows its connection and lets you:

- **Remove access:** this also stops the app. It will have to ask again.
- **Allow a new request**, after you denied an app. This gives no access: the app still has to ask.

Some apps from the same developer share one access. Your choice then applies to all of them, and Tsuyu names them.

**Everything works** means that the app is connected and allowed. Tsuyu cannot tell whether each feature of the app works.

## Automatic startup

Open **Settings › At startup** and choose **Turn on**. Tsuyu then starts by itself after the TV restarts or after an update.

- **Keep USB debugging on.** If you turn it off, Tsuyu stops and does not turn it back on for you.
- **The authorization is renewed in the background,** about every twelve hours. If the TV stays off for a long time, Android can still ask for it again. Choose **Renew authorization**, then accept Android's request.
- **Permanent authorization** (optional) removes this time limit. It applies to every device or app allowed to debug your TV, not only to Tsuyu.
- **To be confirmed on this TV** means that your TV gives Tsuyu no way to check. Restart the TV to see whether Tsuyu comes back.

**Turn off** stops the automatic start and the background renewal. Tsuyu keeps running until it is paused or the TV restarts.

## Pause

Choose **Pause** on Home, then confirm with **Stop Tsuyu**. Connected apps lose their access, and Tsuyu stays off even after a restart. Your settings and choices are kept, except temporary access.

Choose **Resume** on Home to start again. Android may ask for its authorization again.

## Updates

| | Standalone file | Store file |
| --- | --- | --- |
| Updates | From Tsuyu, using the releases on GitHub | By the store that installed it. If you downloaded the file from GitHub, install each new version yourself |
| Everything else | Same app | Same app |

With the standalone file:

- **Settings › Updates** checks for a new version and installs it. Tsuyu must be running, with **At startup** turned on. It then restarts by itself.
- **Automatic updates** is off by default. When it is on, Tsuyu looks for a new version about once a day and installs it when no app is using Tsuyu.
- **Test versions** also offers versions that are not final.
- **Before installing,** Tsuyu checks that the file is complete and signed by the same developer. If a check fails, nothing is installed.

You can switch between the two files and keep your settings, but only by installing a later version. Automatic updates are turned off after any update that Tsuyu did not install itself. If you use the store file, turn on **At startup** so Tsuyu comes back after an update.

Coming from 0.4.0 or earlier? Install [0.5.0](https://github.com/Sygix/Tsuyu/releases/tag/v0.5.0) first.

## Discover

Discover lists apps that work with Tsuyu, even while Tsuyu is stopped. Filter them by category, open an app's official page, or scan its QR code. Tsuyu does not download or install these apps.

- **The [official list](https://github.com/Sygix/Tsuyu-compatible-apps)** contains apps that were tested with Tsuyu.
- **Manage sources** lets you refresh the lists, or add and remove lists published by other people. Tsuyu does not check those.
- **Offline,** Tsuyu shows the last list it saved.

Tsuyu asks GitHub only for the list. It never sends the apps you have installed or the access you gave.

## Language

Tsuyu follows the language of your TV, or uses English if that language is not available. **Language**, on Home or in Settings, lets you choose another one. Only Tsuyu changes.

## Troubleshooting

**Help › Troubleshooting** explains each message and opens the screen you need. The most common ones:

| What you see | What to do |
| --- | --- |
| **USB debugging not found** | Turn on USB debugging in the TV's developer options, then come back to Tsuyu |
| **Answer the Android window**, but no window is visible | During the first launch, choose **Show the window**. Tick **Always allow**, choose **Allow**, then reopen Tsuyu |
| **The TV refused the connection** | Ask for the authorization again, then accept Android's request |
| **The TV did not answer in time** | See whether a request is waiting on the screen, then try again |
| **Tsuyu did not restart** | Choose **Repair**, or open **Settings › At startup** |
| **An app could not connect** | Reopen the app. If it still fails, stop and restart Tsuyu |
| **An app says that Shizuku is missing** | The app looks for the Shizuku app itself, so it cannot use Tsuyu. Ask its developer to read the [developer guide](developers.md#detecting-tsuyu) |

Still stuck? [Open an issue](https://github.com/Sygix/Tsuyu/issues/new/choose) with your TV's brand, model and Android version. Leave out personal data such as IP addresses and serial numbers.

## Compatibility

Tsuyu can be installed on Android TV and Google TV from Android 9. The TV must also accept a debugging connection from itself; some TVs do not. Automatic startup depends on the TV too: some block apps from starting by themselves.

| Where | What was tested |
| --- | --- |
| TCL Google TV, Android 14 | Tsuyu's main use, on a real TV |
| Emulators, Android 9 to 12 and 14 | Tsuyu's service and its connection with apps |
| Android 13 | Not tested |

Below Android 14, Android's authorization window was never tested on the TV itself.
