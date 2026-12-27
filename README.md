<div align="center">

# Kids TV Launcher

**Turn a cheap Android TV box into a kids' TV. A PIN-locked app list, daily time limits and bedtime, all controlled from a parent's phone.**

No root, no cloud, no account: everything runs on the box and stays on your home Wi-Fi.

[![Release](https://img.shields.io/github/v/release/trungtnm/kids-tv-launcher)](https://github.com/trungtnm/kids-tv-launcher/releases/latest)
![Platform: Android TV](https://img.shields.io/badge/platform-Android%20TV-3ddc84)
![Kotlin 2.0](https://img.shields.io/badge/Kotlin-2.0-7f52ff)
![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose-4285f4)
![minSdk 28](https://img.shields.io/badge/minSdk-28-blue)
![License: MIT](https://img.shields.io/badge/license-MIT-green)

<img src="docs/media/hero.png" alt="A profile's home screen on the TV next to the parent's phone admin page" width="860" />

[English](README.md) | [Tiếng Việt](README.vi.md) · [**Download the APK**](https://github.com/trungtnm/kids-tv-launcher/releases/latest) · [Parent guide](docs/parent-guide.md) · [Development guide](DEVELOPMENT.md)

</div>

## Why

A cheap Android TV box in a child's room comes with a browser, an app store and
YouTube. The parental controls available for it tend to need a cloud account, a
subscription or a rooted device, and many cannot stop a child from simply opening
Settings. The need is small: show only the apps a parent picked, stop at a set number of
minutes, lock at bedtime, and change any of it from the sofa without touching the TV
remote. This app does that and nothing more, entirely on the box.

## What you get

| | |
|---|---|
| 🧸 **A plain home screen** | Only the apps a parent picked: no ads, no recommendations. One profile per child, each with its own app list, daily minutes and bedtime. |
| 🔒 **A PIN on everything else** | Any app outside the list, including Settings and the Play Store, asks for the parent PIN. |
| ⏰ **Limits that end kindly** | When time is up, or at bedtime, the TV shows a friendly message and an illustration instead of cutting out. |
| 📱 **Remote control from the sofa** | Phone web admin: pause the TV, grant extra time, close the running app, launch an app, play a pasted YouTube link, set a sleep timer, turn the TV off or wake it. |
| 🎙 **Voice messages** | Record a message on the phone; the TV pauses, plays it, and offers a "Keep watching" button 30 seconds later. |
| 📊 **A viewing report** | What was watched today and a 7-day chart. |
| 🔓 **Parent mode** | Unlocks everything for 15 minutes without counting against the child. |
| 🌐 **Vietnamese and English** | On both the TV and the phone. |
| 🏠 **Stays at home** | Everything runs on the box and stays on the home Wi-Fi. There is no server, no account and no telemetry. |

<p align="center">
  <img src="docs/media/tour.gif" width="640" alt="Tour of the TV screens: home, parent PIN, a locked app, bedtime" />
</p>

## Quick start

Take the APK from the [latest release](https://github.com/trungtnm/kids-tv-launcher/releases/latest), or [build it yourself](#build-from-source). With developer options on (Settings → Device Preferences → About → press Build 7 times, then enable USB or network debugging):

```sh
adb connect <BOX_IP>:5555
adb install -r app-release.apk
adb shell settings put secure enabled_accessibility_services com.kidstv.launcher/com.kidstv.launcher.GuardService
adb shell settings put secure accessibility_enabled 1
adb shell pm disable-user --user 0 com.google.android.tvlauncher
adb shell input keyevent KEYCODE_HOME
```

The TV now asks you to create a parent PIN. The full steps, including how to undo it all, are in the [development guide](DEVELOPMENT.md#first-install-on-a-box).

## Screenshots

**On the TV** (captured from a real box)

| Home screen of a profile | Apps outside the list are locked |
|---|---|
| ![Home screen](docs/screenshots/en/tv-home.jpg) | ![Locked app](docs/screenshots/en/tv-app-locked.jpg) |

| Bedtime | Entering the parent PIN |
|---|---|
| ![Bedtime](docs/screenshots/en/tv-bedtime.jpg) | ![PIN entry](docs/screenshots/en/tv-pin.jpg) |

**On the phone** (the admin page rendered with sample data)

| Control | Manage | Reports |
|---|---|---|
| <img src="docs/screenshots/en/web-control.png" width="260" alt="Control tab"> | <img src="docs/screenshots/en/web-manage.png" width="260" alt="Manage tab"> | <img src="docs/screenshots/en/web-report.png" width="260" alt="Reports tab"> |

## How it works

One Android app (Kotlin, Jetpack Compose, minSdk 28) with no backend:

```
 Phone browser ──HTTP :8765──▶ WebServer (NanoHTTPD, JSON API + admin page)
               ──HTTPS :8766─▶
                                   │ commands
                                   ▼
 TV remote ──▶ LauncherActivity   Store (policy.json, usage.json, decide())
               LockActivity  ◀──── ▲
                                   │ verdict
              GuardService (AccessibilityService)
              watches the foreground app, blocks, counts time
```

- **Blocking.** A `GuardService` accessibility service receives a window-change event
  whenever an app comes to the front, asks `Store.decide(pkg)` for a verdict and, on a
  block, opens `LockActivity` on top and closes the app. A 15-second tick counts viewing
  time and re-checks the policy. The order of precedence is: parent mode, pause, extra
  time, bedtime, daily quota, allowed app list.
- **Why an accessibility service.** The box firmware offers no Device Owner and a single
  user, so Android's own restricted profiles are not available. This is the one mechanism
  that works without root.
- **Admin page.** A single `index.html` with plain JavaScript and no build step, served
  from the app's assets and talking to a small JSON API. Login is the parent PIN
  (salted SHA-256) and returns a token; five wrong PINs lock entry for a minute.
- **Storage.** Two JSON files written atomically (temp file and rename). The code is
  about 1,600 lines of Kotlin.

The [development guide](DEVELOPMENT.md) covers the full API, debugging and the lessons
learned on real hardware.

## Build from source

You need JDK 17, the Android SDK (`platforms;android-34`, `build-tools;34.0.0`) and
`adb`. The quick start above uses a prebuilt APK from the
[latest release](https://github.com/trungtnm/kids-tv-launcher/releases/latest).

```sh
git clone https://github.com/trungtnm/kids-tv-launcher.git
cd kids-tv-launcher
echo "sdk.dir=$ANDROID_HOME" > local.properties   # path to your Android SDK
./gradlew assembleRelease
```

The APK lands in `app/build/outputs/apk/release/app-release.apk` (about 2 MB). It is
signed with the local debug key, which is enough for sideloading at home.

Install it with the [quick start](#quick-start) commands above, using the APK path printed here.

## Using the web admin

1. On the TV choose **Parents** and enter the PIN. A QR code appears at the top of the
   screen.
2. Scan it with your phone (same Wi-Fi) and sign in with the PIN. On iOS, Share → Add to
   Home Screen gives it an app icon.
3. **Control** pauses the TV, grants time, launches or closes apps and plays YouTube
   links. **Manage** edits each child's profile and allowed apps. **Reports** shows
   viewing time.

Day-to-day use and an FAQ are in the [parent guide](docs/parent-guide.md).

## FAQ

**Does it need root, a cloud account or the internet?** No. An accessibility service on the
box does the blocking, and the phone talks to the box over your home Wi-Fi.

**Can my child just open Settings or the Play Store?** Not without the PIN. Anything outside
the allowed list is blocked and asks for it.

**Does it filter what plays inside an app?** No. It controls which apps open and for how long;
use YouTube Kids or a family DNS filter for content.

**How do I go back to the stock launcher?** The [development guide](DEVELOPMENT.md#uninstall)
has the uninstall steps.

**Where do I start as a parent?** The [parent guide](docs/parent-guide.md) covers day-to-day use.

## Limits

- It controls which apps open and for how long. It does not filter content inside an
  app, so use YouTube Kids or a family DNS filter for that.
- The admin page uses plain HTTP until you install the box's own certificate on your phone, so
  keep it on the home network and never forward the ports.
- A technical teenager can factory-reset the box with its hardware button.
- Unit tests cover the timers, the lock decisions and the web API's sign-in check; how
  streaming apps react still has to be tried on a real box.

## Roadmap

- Expiring login tokens.
- Per-app time budgets, in addition to the per-profile daily limit.
- A one-step installer for people without a computer, via wireless ADB pairing.
- Weekday and weekend schedules.

## Built with coding agents

Most of the code was written by coding agents working from my instructions, which is
why the commit history comes from an agent account. I set the product direction, and the
hardware lessons in the development guide come from testing on a real Amlogic box
running Android TV 12.

## License

[MIT](LICENSE)
