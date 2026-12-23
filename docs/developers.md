# Supporting Tsuyu in an Android TV app

This page is for developers and coding agents. It contains what you need to use Tsuyu from a TV app without reading its source.

**In short:** Tsuyu implements the server side of the [Shizuku API](https://github.com/RikkaApps/Shizuku-API) (version 13). Use the official Shizuku client library, unchanged. There is no Tsuyu SDK.

1. [Add the library](#1-add-the-library)
2. [Follow the connection](#2-follow-the-connection)
3. [Ask for access](#3-ask-for-access)
4. [Do the privileged work](#4-do-the-privileged-work)
5. [Handle the end of access](#5-handle-the-end-of-access)

Then: [what shell access allows](#what-shell-access-allows) · [detecting Tsuyu](#detecting-tsuyu) · [opening Tsuyu](#opening-tsuyu) · [differences from Shizuku](#differences-from-shizuku) · [TV advice](#tv-advice) · [testing](#testing) · [getting listed](#getting-listed) · [checklist](#checklist)

## 1. Add the library

The library is on Maven Central. These samples were compiled with 13.1.5.

```kotlin
dependencies {
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
}
```

Declare the provider that receives the connection:

```xml
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <queries>
        <package android:name="fr.sygix.tsuyu" />
    </queries>

    <application>
        <provider
            android:name="rikka.shizuku.ShizukuProvider"
            android:authorities="${applicationId}.shizuku"
            android:enabled="true"
            android:exported="true"
            android:multiprocess="false"
            android:permission="android.permission.INTERACT_ACROSS_USERS_FULL" />
    </application>
</manifest>
```

- **Authority:** it must be exactly your package name followed by `.shizuku`. Tsuyu looks for that provider and no other.
- **Permission:** the `provider` library adds `moe.shizuku.manager.permission.API_V23` to your merged manifest. Tsuyu connects only to apps that request it. It is not an Android runtime permission, so never pass it to `requestPermissions()`.
- **`<queries>`:** needed only to [detect](#detecting-tsuyu) Tsuyu.

## 2. Follow the connection

Tsuyu sends its binder to your provider when it starts, and each time your app's process starts. You do not connect; you listen.

```kotlin
private val onReceived = Shizuku.OnBinderReceivedListener { refresh() }
private val onDead = Shizuku.OnBinderDeadListener { refresh() }

fun start() {
    Shizuku.addBinderReceivedListenerSticky(onReceived)
    Shizuku.addBinderDeadListener(onDead)
}

fun stop() {
    Shizuku.removeBinderReceivedListener(onReceived)
    Shizuku.removeBinderDeadListener(onDead)
}
```

- **Use the sticky variant.** It also calls you when the binder arrived before you registered.
- **Expect several calls.** Tsuyu can stop, update or restart while your app runs. After `onBinderDead`, a new `onBinderReceived` follows if Tsuyu comes back.
- **The binder alone gives no access.** It arrives even when the user denied your app.
- **Before the binder arrives,** `Shizuku` calls such as `checkSelfPermission()` throw `IllegalStateException`.
- **Several processes:** call `ShizukuProvider.enableMultiProcessSupport(…)` early in each process that uses the API, as the library documents.

## 3. Ask for access

```kotlin
enum class Access { NOT_CONNECTED, NOT_ASKED, DENIED, GRANTED }

fun access(): Access = try {
    when {
        !Shizuku.pingBinder() || Shizuku.isPreV11() -> Access.NOT_CONNECTED
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED -> Access.GRANTED
        Shizuku.shouldShowRequestPermissionRationale() -> Access.DENIED
        else -> Access.NOT_ASKED
    }
} catch (disconnected: RuntimeException) {
    Access.NOT_CONNECTED
}
```

```kotlin
private val onResult = Shizuku.OnRequestPermissionResultListener { code, result ->
    if (code == REQUEST_ACCESS) {
        if (result == PackageManager.PERMISSION_GRANTED) runFeature() else explainDenied()
    }
}

fun askForAccess() {
    Shizuku.requestPermission(REQUEST_ACCESS)
}
```

Register `onResult` with `Shizuku.addRequestPermissionResultListener` and remove it with `removeRequestPermissionResultListener`. `requestPermission()` throws if Tsuyu is not connected or cannot open the request, so catch `RuntimeException` around it.

Tsuyu shows its own screen over your app, with four choices. Your app sees only granted or denied, not which duration was chosen:

| User's choice | Result | `shouldShowRequestPermissionRationale()` | Access lasts |
| --- | --- | --- | --- |
| Always allow | Granted | `false` | Until the user removes it |
| Until the app closes | Granted | `false` | Until the last connected process of your app ends |
| Until Tsuyu stops | Granted | `false` | Until Tsuyu stops or restarts, or the TV restarts |
| Deny | Denied | `true` | — |
| Back, or no answer within 2 minutes | Denied | `false` | —, you can ask again |

**After a denial, requests are silent.** `requestPermission()` answers "denied" at once and shows nothing, until the user opens your app's page in Tsuyu and chooses **Allow a new request**. Tell the user that, rather than showing a button that seems to do nothing.

**The library remembers its answers.** `checkSelfPermission()` and `shouldShowRequestPermissionRationale()` keep a `true` answer as long as the connection lives. Therefore:

- After a denial, the rationale can stay `true` in your running process even once the user allowed a new request. When the user presses your button, call `requestPermission()` anyway: Tsuyu gives the current answer.
- A granted result does not guarantee that the next call succeeds. Handle `SecurityException` on privileged calls.

**Limits:** Tsuyu accepts two pending requests per app, each with a different request code. More throw `IllegalStateException`. One request at a time is enough.

## 4. Do the privileged work

### UserService: the usual choice

A UserService is a class of your app that runs in a separate process with shell rights.

```aidl
// IShellService.aidl
package com.example.tv;

interface IShellService {
    void destroy() = 16777114;
    boolean stopApp(String packageName) = 1;
}
```

```kotlin
@Keep
class ShellService : IShellService.Stub() {
    override fun destroy() { exitProcess(0) }

    override fun stopApp(packageName: String): Boolean {
        require(packageName.matches(Regex("[A-Za-z0-9_.]+")))
        return ProcessBuilder("am", "force-stop", packageName).start().waitFor() == 0
    }
}
```

```kotlin
private val args = Shizuku.UserServiceArgs(ComponentName(BuildConfig.APPLICATION_ID, ShellService::class.java.name))
    .processNameSuffix("shell")
    .tag("shell")
    .version(BuildConfig.VERSION_CODE)
    .daemon(false)

private val connection = object : ServiceConnection {
    override fun onServiceConnected(name: ComponentName, binder: IBinder) {
        service = IShellService.Stub.asInterface(binder)
    }

    override fun onServiceDisconnected(name: ComponentName) {
        service = null
    }
}

fun bind() = Shizuku.bindUserService(args, connection)
fun unbind() = Shizuku.unbindUserService(args, connection, true)
```

- **Class:** it needs a public constructor with no argument, or with a single `Context`. Tsuyu tries the `Context` one first. Keep the class and its constructors out of R8's reach.
- **`processNameSuffix`** is required by the library. Use letters, digits, `_`, `.` or `-`.
- **`tag` and `version`:** the tag identifies the service, so keep it stable. A different version replaces the running service. Without a tag, the class name is used.
- **`daemon(false)`** ends the service when your app's last connection closes. The library's default is `true`: the service then outlives your process, but never the access itself, Tsuyu or a restart.
- **Startup:** a service that has not connected after 30 seconds is stopped. `bindUserService` gives no error for this, so set your own timeout.
- **It is not a normal app process.** Your `Application` class is not created, and many `Context` features, such as receivers and content resolvers, do not work.
- **Keep the interface narrow.** Offer `stopApp(packageName)`, not `run(command)`, and check every argument.

### ShizukuBinderWrapper: single system calls

`ShizukuBinderWrapper(binder)` sends the calls of a system service's binder with shell rights. It suits a few calls, but system interfaces are usually hidden and change between Android versions.

### newProcess: avoid it

Tsuyu supports remote processes, up to 16 per app, ended with the process that started them. In the library, `Shizuku.newProcess` is private and planned for removal. Use a UserService.

## 5. Handle the end of access

| What happens | What your app sees |
| --- | --- |
| The user removes access | Tsuyu **force-stops your app**, its UserServices and its remote processes. At the next start, access is `NOT_ASKED` |
| The user pauses Tsuyu, or Tsuyu updates | `onBinderDead`, then `onServiceDisconnected`. After a restart, a new binder arrives |
| The TV restarts | Same. Only "Always allow" and "Deny" are remembered |
| Your last process ends, with "Until the app closes" | Access is over, daemon services included. Ask again when the user next needs it |
| Your app is reinstalled with another signature | The previous choice no longer applies |

If several apps share one Android user ID (`sharedUserId`), Tsuyu treats them as one: a choice applies to all of them.

Save your work as you go, and never assume that you can clean up when access ends.

## What shell access allows

The service runs as user ID 2000, the identity of `adb shell`. It is never root. `Shizuku.getUid()` returns `2000`.

| Usually possible | Not possible |
| --- | --- |
| Install, remove, disable or stop apps | Read other apps' private files (`/data/data/…`) |
| Grant or remove runtime permissions and app-ops | Write to system partitions |
| Read and change system settings, including secure ones | Use permissions that Android does not give to shell |
| Send key presses, read logs and system information | Anything that needs root |

This varies with the Android version and the TV's firmware. Check at run time: `Shizuku.checkRemotePermission("android.permission.WRITE_SECURE_SETTINGS")` tells you whether the shell holds a permission. Some firmware refuses an operation even so, so check the result as well.

## Detecting Tsuyu

**Use the binder, not a package name.** `Shizuku.pingBinder()` returning `true` means that a compatible service is running. It works with Shizuku and Tsuyu alike.

> [!WARNING]
> Checking that `moe.shizuku.privileged.api` is installed makes your app report Shizuku as missing on a TV that uses Tsuyu. This is the most common reason why an app does not work with Tsuyu.

Look for the package only to choose what to tell the user when nothing is connected:

```kotlin
fun tsuyuInstalled(context: Context): Boolean = try {
    context.packageManager.getPackageInfo("fr.sygix.tsuyu", 0)
    true
} catch (missing: PackageManager.NameNotFoundException) {
    false
}
```

| State | What to offer |
| --- | --- |
| Binder alive | Your feature, or your request for access |
| No binder, Tsuyu installed | "Open Tsuyu" |
| Not installed | A short explanation, with `https://github.com/Sygix/Tsuyu` as a QR code |

Give the binder a few seconds after your app starts before you report that nothing is connected.

## Opening Tsuyu

```kotlin
fun openTsuyu(activity: Activity) {
    val intent = Intent(Intent.ACTION_MAIN)
        .setComponent(ComponentName("fr.sygix.tsuyu", "fr.sygix.tsuyu.MainActivity"))
    val options = if (Build.VERSION.SDK_INT >= 34) {
        ActivityOptions.makeBasic().setShareIdentityEnabled(true).toBundle()
    } else null
    try {
        activity.startActivity(intent, options)
    } catch (missing: ActivityNotFoundException) {
        showInstallHelp()
    }
}
```

- **Start it from an activity, without `FLAG_ACTIVITY_NEW_TASK`,** so that Back returns to your app.
- **Shared identity (Android 14 and later):** once Tsuyu is ready, it offers "Return to *your app*". On older versions, or without it, the user presses Back.
- **No result and no extras:** Tsuyu ignores extras and never returns by itself. Your binder listener tells you when it is ready.
- **`getLaunchIntentForPackage()` returns `null`:** Tsuyu is a TV app. Use the component above or `getLeanbackLaunchIntentForPackage()`.

`MainActivity` is the only screen you may open. There is no link to a specific page, such as your app's page.

## Differences from Shizuku

| Topic | With Tsuyu |
| --- | --- |
| Package | `fr.sygix.tsuyu`. Nothing is installed under `moe.shizuku.privileged.api` |
| Rights | Shell only, never root. No Sui |
| Duration | The user can give temporary access |
| Android permission | `API_V23` is not declared by Tsuyu, so `checkSelfPermission(API_V23)` on a `Context` never says granted. Use `Shizuku.checkSelfPermission()` |
| Removing access | Force-stops your app |
| UserService `destroy()` | **Not called.** Tsuyu ends the process directly. Keep `destroy()` for Shizuku, but do not rely on it to save or clean up |
| Shizuku's own features | No `rish`, no terminal, no root mode |
| Android users | Tsuyu serves the Android user it runs for, not other profiles |

If both are running, the library keeps the first connection it receives.

## TV advice

- **Ask when the user starts the feature,** not when your app opens. A request takes the whole screen.
- **Say why first,** in one sentence, with one button. The user then knows what the Tsuyu screen is about.
- **Wait for the result** before trying another method. The answer takes as long as the user needs to pick up the remote.
- **Keep a working path without access.** Hide or explain what needs it.
- **Make everything reachable with the D-pad,** with a visible focus. When the request closes, put focus back on the button that opened it.
- **Do not ask in a loop,** and never from the background.
- **Write for the couch:** "Open Tsuyu", not "Start the Shizuku service over ADB".

## Testing

Test on a TV, or on an Android TV emulator with a recent system image:

1. Turn on developer options and USB debugging.
2. On the emulator, run `adb tcpip 5555` from your computer. Tsuyu connects to this local port. Run it again after each restart of the emulator. This was tested with Android 14; it did not work on our Android 9 image.
3. Install Tsuyu from [Releases](https://github.com/Sygix/Tsuyu/releases), open it and follow the guide.
4. Install your app and use its feature.

Go through these cases with the D-pad only:

- [ ] Tsuyu not installed, installed but stopped, and running
- [ ] Each of the four choices, and Back
- [ ] A denial, then a second request, then **Allow a new request** in Tsuyu
- [ ] Access removed in Tsuyu while your app is open
- [ ] Tsuyu paused, then resumed, while your app is open
- [ ] The TV restarted

In Tsuyu, **Apps** › your app shows how far the connection got. If your app is missing from the list, its merged manifest does not request `API_V23`. If Tsuyu could not contact it, check the provider's authority.

`adb logcat -s TsuyuServer` shows the errors on Tsuyu's side.

## Getting listed

**Discover**, in Tsuyu, shows the apps of the [official catalog](https://github.com/Sygix/Tsuyu-compatible-apps). To propose yours, open a pull request there with:

- an entry in `apps.json`: `packageName`, `name`, `summary`, `url` and `category` (`tools` or `personalization`);
- a file `verification/<packageName>.md` saying which app, Tsuyu and Android versions you tested, what works with the remote and which feature worked through Tsuyu.

The link must be an official HTTPS page, not an APK. You can also publish your own list with the same format; users add it under **Manage sources**. The catalog's README has the exact rules.

## Checklist

For a review, by you or by a coding agent:

- [ ] `dev.rikka.shizuku:api` and `:provider` are both present, and the provider's authority is `${applicationId}.shizuku`
- [ ] No test for `moe.shizuku.privileged.api`
- [ ] Sticky binder listener and dead listener registered, and both removed
- [ ] Access checked before each use, and `RuntimeException` handled on every `Shizuku` call
- [ ] The request follows a user action, and its result is awaited
- [ ] A denial explains how to allow a new request in Tsuyu
- [ ] UserService with a process suffix, a stable tag, a version, and a class kept from R8
- [ ] Nothing important depends on `destroy()`
- [ ] The app is still usable without access

Something missing or wrong here? [Start a discussion](https://github.com/Sygix/Tsuyu/discussions).
