# Development guide

For anyone who wants to build, change or extend Kids TV Launcher, and for the person
installing it on a box. The guide for parents is [docs/parent-guide.md](docs/parent-guide.md)
([Tiếng Việt](README.vi.md)).

## Overview

A single Android app (`com.kidstv.launcher`) written in Kotlin and Jetpack Compose, with
no backend. minSdk 28, targetSdk 34.

| Part | File | Role |
|---|---|---|
| Home screen | `LauncherActivity.kt` | App grid, profile picker, time-lock state, QR code of the admin page |
| Lock screen | `LockActivity.kt` | Shows why the TV is locked, PIN entry and creation, granting extra time |
| Voice message | `VoiceController.kt`, `VoiceTimeline.kt`, `VoiceVolume.kt`, `VoiceActivity.kt` | Plays a parent's recording over the running app, the timing of each step, the volume while it plays, the screen the child sees |
| UI components | `Ui.kt` | Backdrop, focusable cards, buttons, PIN pad, lock illustrations, QR code (ZXing) |
| Texts | `Strings.kt` | Every text shown on the TV or returned to the web page, in Vietnamese and English |
| Guard service | `GuardService.kt` | Accessibility service: watches the foreground app, blocks, counts time, sleep timer, wake |
| Policy | `Store.kt` | Profiles, PIN, login tokens, viewing time, language, the `decide()` function |
| App list | `Apps.kt` | Lists and launches apps, loads banners and icons |
| Web server | `WebServer.kt` | NanoHTTPD on port 8765 (HTTP) and 8766 (HTTPS), JSON API, serves the admin page |
| Certificates | `TlsIdentity.kt` | The box's own certificate authority and the server certificate for HTTPS |
| Local name | `Mdns.kt` | Answers mDNS queries for `kidstv.local` with the box's LAN address |
| Admin page | `assets/web/index.html` | One HTML file with plain JavaScript and no build step |
| Certificate setup page | `assets/web/trust.html` | Steps for installing the box's certificate on a phone, served at `/trust` |

The Kotlin files live in `app/src/main/java/com/kidstv/launcher/`.

### How blocking works

1. The system sends `TYPE_WINDOW_STATE_CHANGED` to `GuardService` whenever a new window
   comes to the front.
2. The service ignores system surfaces (`Store.isSystemSurface`), records the package in
   `Store.currentPkg`, then calls `Store.decide(pkg)`.
3. On `Verdict.Block`, the service opens `LockActivity` on top. For time locks (pause,
   bedtime, daily quota) the blocked app is also closed so playback stops.
4. A 15-second tick adds viewing time to the active profile and re-checks the policy.
   Commands from the web page call `recheck()` so they apply at once instead of waiting
   for the tick.

Order of precedence in `decide()`: parent mode → pause → extra time (`overrideUntil`) →
bedtime → daily quota → allowed app list.

### Powering off

The sleep timer, the `off` action and an unanswered voice message all end in
`GuardService.powerOff()`. It calls `Store.endViewing()`, which sets the same pause flag as
the `pause` action, then goes home, closes the app and puts the box to sleep. The TV
therefore stays paused after it is switched back on, until a parent resumes it.

### Voice messages

1. The phone sends the recording as the raw body of `POST /api/voice`. `WebServer` streams
   it to the cache directory and checks that it has a sound track of at most 60 seconds
   before anything on the TV is interrupted.
2. `VoiceController.start()` remembers the app in front and the extra time left, sends a
   media "pause" key, takes transient audio focus and opens `VoiceActivity`.
3. `VoiceTimeline` holds the timing: playing, waiting for 30 seconds, "Keep watching"
   offered, and power-off 3 minutes after the voice ended.
4. The button closes the screen, which reveals the app underneath, and gives back the extra
   time that passed. Quota is not affected because the launcher itself is in front.

`VoiceVolume` raises the media volume to the maximum just before the recording starts and
puts the old level and mute state back when it ends or is cut short. The old level is kept
on disk, so a message cut short by a crash or a power cut is undone when the guard service
next starts.

While a message is on the TV, `GuardService` puts `VoiceActivity` back in front of anything
that covers it, including the home screen. The recording is deleted once it has been played.

Over HTTPS the page records from the microphone with `getUserMedia` and `MediaRecorder`: one
tap starts, the next one sends. A recording that reaches the time limit, or that the phone
ends by itself, is kept for the parent to listen to and is not sent. Chrome produces WebM with
Opus, older iPhones MP4 with AAC.

Browsers block `getUserMedia` on plain HTTP, so there the page records through a file input.
iOS may offer only its video recorder for it, so any file with a sound track is accepted and
only the sound is played.

### HTTPS

The same server answers on two ports: HTTP on 8765 and HTTPS on 8766. No public authority
issues certificates for `kidstv.local` or a home IP address, so the box is its own authority
(`TlsIdentity.kt`):

- The authority is created once, on first use, and kept in `files/https-ca.json`. Its private
  key never leaves the box; `/kidstv-ca.crt` serves only the certificate. Losing the file means
  every phone has to install the new certificate.
- Critical name constraints limit it to `kidstv.local` and the private IPv4 ranges, so a stolen
  key cannot be used against a phone on any Internet site.
- The server certificate covers `kidstv.local` and the current LAN address. It exists only in
  memory. The key manager checks it at every TLS handshake and replaces it when the address
  changes or less than 30 days are left. Phones do not notice, because they trust the authority.
  A box that starts with its clock in the past uses the time the app was last updated instead.
- It lasts 397 days. Apple refuses more than
  [825 days](https://support.apple.com/103769), and requires the name in the subject
  alternative name and the server authentication key usage.

HTTP is not redirected by the server, which cannot know whether a phone has the certificate:
a phone without it would land on a warning page. Instead the page probes the HTTPS address and
moves there only when the browser accepts it, so old bookmarks keep working on every phone.
On HTTP the voice message card links to `/trust`. For the same reason HTTPS has its own port:
browsers may try `https://` first for a typed address, and must then fall back to HTTP without
a warning. Do not send `Strict-Transport-Security`; it would apply to port 8765 as well.

### Storage

Two JSON files in the app's `files` directory, written to a temporary file and renamed:

- `policy.json`: PIN salt and SHA‑256 hash, login tokens, profiles, active profile, pause
  flag, `overrideUntil`, `sleepAt`, `lang`.
- `usage.json`: seconds watched per day, profile and package; the last 14 days are kept.

The shared preferences file `voice_volume` holds the volume to go back to, only while a voice
message plays.

Parent mode lives only in memory and ends after 15 minutes, when the screen turns off,
or when the process restarts.

### Languages

The app has its own language setting (`Store.lang`, `"vi"` or `"en"`) instead of
following the system locale, so parents can change it from the phone and the TV follows
immediately. Until it is set, it defaults to Vietnamese on a box whose system language
is Vietnamese and to English otherwise.

- TV texts and web error messages are entries of the `S` enum in `Strings.kt`; use
  `S.NAME.text(args)`.
- The admin page has its own `TEXT` table in `index.html`; use `t('key', args)`. It takes
  the language from `/api/status` and `/api/state`.
- When you add a text, add both languages in the same place.

The only text that follows the system locale is the accessibility service description in
`res/values/strings.xml` and `res/values-vi/strings.xml`, because Android's own Settings
screen shows it.

### Stable address

The router may give the box a new IP address at any time, so `Mdns.kt` is a small mDNS
responder that answers `kidstv.local` with the current LAN address. It starts with the
guard service, holds a Wi‑Fi multicast lock, and reopens its socket when the address
changes.

- It answers A queries, and answers AAAA queries with an NSEC record ("only A exists")
  so that Apple devices do not wait for an IPv6 answer.
- Queries from a source port other than 5353 get a plain unicast DNS reply, which is
  what Android 12+ phones expect from their system resolver.
- The QR code on the TV still encodes the IP address, because that works on every
  phone. The login page then probes `https://kidstv.local:8766`, HTTPS on the same IP address
  and `http://kidstv.local:8765`, in that order (`host` and `httpsPort` of `/api/status`), and
  moves to the first one the phone can reach before signing in, so the saved bookmark and the
  login token belong to the stable name. A parent who is already signed in is only moved to
  HTTPS, where they sign in once more.

To test from a Mac: `dns-sd -G v4v6 kidstv.local`.

## Requirements

- JDK 17
- Android SDK: `platforms;android-34`, `build-tools;34.0.0`
- `adb`

On macOS with Homebrew:

```sh
brew install openjdk@17 android-platform-tools
brew install --cask android-commandlinetools
sdkmanager "platforms;android-34" "build-tools;34.0.0"
```

## Build

```sh
export JAVA_HOME=/opt/homebrew/opt/openjdk@17
echo "sdk.dir=/opt/homebrew/share/android-commandlinetools" > local.properties
./gradlew assembleRelease
```

The result is `app/build/outputs/apk/release/app-release.apk` (about 2 MB, R8 enabled).

The release build is signed with the build machine's debug key. That is enough for
sideloading onto a device at home, but every update must be signed with the same
`~/.android/debug.keystore`; otherwise `adb install -r` refuses it and the app has to be
uninstalled, which loses its data.

## Test

```sh
./gradlew testDebugUnitTest
```

The tests run on the computer with Robolectric (Android 12, like the reference box). They
drive the real `Store`, `GuardService` and `WebServer`; only Android's media decoder is
replaced. `Store.clock` lets a test move time. The first run downloads the Android runtime
that Robolectric needs.

## First install on a box

The install file `kids-tv-launcher.apk` is on the
[Releases](https://github.com/trungtnm/kids-tv-launcher/releases/latest) page, or build
it as described above.

**1. Turn on debugging on the box**

On the TV, open Settings → Device Preferences → About and press "Build" 7 times. Go
back, open "Developer options" and turn on "USB debugging" (on some boxes "Network
debugging"). Note the box's IP address under Settings → Network.

**2. Install `adb` on a computer**

- Mac: `brew install android-platform-tools`
- Windows and Linux: download "SDK Platform-Tools" from the Android Developers site and
  unpack it.

**3. Install the app and enable the guard service**

On the first command the TV asks whether to allow this computer; choose "Always allow"
and press OK.

```sh
adb connect <BOX_IP>:5555
adb install -r kids-tv-launcher.apk
adb shell settings put secure enabled_accessibility_services com.kidstv.launcher/com.kidstv.launcher.GuardService
adb shell settings put secure accessibility_enabled 1
adb shell pm disable-user --user 0 com.google.android.tvlauncher
adb shell input keyevent KEYCODE_HOME
```

The fifth command disables Google's stock launcher so the Home button always lands on
the new home screen. The TV now shows "Create a parent PIN"; the remaining steps are in
[docs/parent-guide.md](docs/parent-guide.md#setup).

**4. Turn on the family filter (recommended)**

Block adult sites in every app with Cloudflare's family DNS:

```sh
adb shell settings put global private_dns_specifier family.cloudflare-dns.com
adb shell settings put global private_dns_mode hostname
```

**5. Turn debugging off**

The app does not need debugging to run; everything set above survives turning it off
and survives reboots. Turn "USB debugging" off in "Developer options" when you are done,
and turn it back on only to update or debug the app.

## Updating on a box

```sh
adb connect <BOX_IP>:5555
adb install -r app/build/outputs/apk/release/app-release.apk
```

An update keeps the PIN, profiles and viewing time. After `adb install -r` the system
re-binds the accessibility service within a few seconds; check with:

```sh
adb shell dumpsys accessibility | grep "Bound services"
```

Two things to know when reinstalling:

- The process restarts, so an active parent mode ends.
- Viewing time not yet written to disk (up to about a minute) is lost.

## Uninstall

```sh
adb shell pm enable com.google.android.tvlauncher
adb uninstall com.kidstv.launcher
adb shell settings put global private_dns_mode off
```

The box returns to Google's stock launcher. Uninstalling erases the PIN and every
profile, so it is also how to recover from a forgotten PIN: uninstall, then install
again from step 3 of the first install.

## Debugging

The app logs with the tag `KidsTV` for every web command, every block and every wake
request:

```sh
adb logcat -s KidsTV
```

Other useful commands:

```sh
# App in the foreground
adb shell dumpsys activity activities | grep mResumedActivity
# Whether the box is awake or asleep
adb shell dumpsys power | grep mWakefulness=
# Recent wake and sleep reasons
adb logcat -d | grep -E "Waking up|Going to sleep"
# Capture the TV screen
adb exec-out screencap -p > screen.png
```

The video layer of streaming apps usually captures as black. To see whether a video is
playing, use `adb shell dumpsys media_session`.

### Trying the admin page without a box

`index.html` only calls `fetch` on `/api/*`. To view it on a computer, make a copy of
the file and insert, before the first `<script>` tag, a snippet that sets
`localStorage.token` and `localStorage.tab` and replaces `window.fetch` with a function
returning a sample state object (set its `lang` to `"vi"` or `"en"`). The images
`docs/screenshots/web-*.png` and `docs/screenshots/en/web-*.png` were rendered this way
with headless Chrome:

```sh
"/Applications/Google Chrome.app/Contents/MacOS/Google Chrome" --headless=new \
  --force-device-scale-factor=2 --window-size=500,1190 \
  --screenshot=out.png file:///path/to/the-copy.html
```

Headless Chrome does not allow a window narrower than 500 px; a capture at a smaller
width is cropped on the right rather than showing a page that overflows.

## Admin page API

Every call except `status` and `login` needs the `X-Token` header. Request bodies are
UTF‑8 JSON.

| Method | Path | Content |
|---|---|---|
| GET | `/api/status` | `hasPin`, `lockoutSec`, `lang`, `host` (the mDNS name), `httpsPort` (0 when HTTPS is off) |
| POST | `/api/login` | `{"pin": "..."}`, returns `token` |
| GET | `/api/state` | Profiles, lock state, running app, viewing time, app list, `lang` |
| POST | `/api/policy` | Saves `profiles` and `switchLocked`, returns the state |
| POST | `/api/action` | `{"type": ...}`, returns the state |
| POST | `/api/voice` | Raw bytes of a recording (up to 64 MB and 60 seconds) to play on the TV, returns the state |
| GET | `/api/icon?pkg=…&token=…` | PNG icon of an app |

| `type` | Parameters | Effect |
|---|---|---|
| `pause`, `resume` | | Pause the TV or let it continue |
| `extra` | `minutes` | Ignore the quota and bedtime for that many minutes; 0 cancels |
| `profile` | `id` | Switch the active profile |
| `lock` | | End parent mode |
| `home` | | Go to the home screen |
| `close` | | Go to the home screen and close the running app |
| `wake` | | Wake the box |
| `off` | | End viewing (as `pause` does), close the running app and turn the box off |
| `launch` | `pkg` | Launch an app if the policy allows it |
| `youtube` | `url` | Play a video in `com.google.android.youtube.tv` |
| `sleep` | `minutes` | Set the sleep timer, which ends like `off`; 0 cancels |
| `lang` | `lang` | Set the language of the TV and the admin page: `vi` or `en` |
| `pin` | `current`, `pin` | Change the PIN; revokes every token and returns a new one |

The `voice` field of the state is `playing`, `waiting` or `can_resume` while a message is on
the TV, and empty otherwise.

Two more addresses need no token: `/trust`, the certificate setup page, and `/kidstv-ca.crt`,
the box's authority certificate.

Errors come back as `{"error": "..."}` with status 400, 401 (bad token; the page signs
out), 403 (wrong current PIN when changing it), 404 or 413 (recording too large). Five wrong PINs lock PIN entry
for 60 seconds, shared between the web page and the TV lock screen.

## Lessons from the real device

These decisions come from testing on an Amlogic box running Android TV 12. Keep them
when changing the code.

- **No Device Owner.** The firmware does not declare `android.software.device_admin`,
  and the system allows a single user, so Android TV's built-in restricted profile is
  not available either. All locking relies on the accessibility service.
- **The stock launcher must be disabled.** `cmd package set-home-activity` reports
  success, but the Home button keeps going to `com.google.android.tvlauncher` until that
  package is disabled.
- **Do not call `GLOBAL_ACTION_HOME` before opening the lock screen.** The two race and
  the home screen can cover the lock screen. `LockActivity` goes home by itself when it
  closes.
- **Read the request body as UTF‑8 by hand.** NanoHTTPD's `parseBody` decodes as
  US‑ASCII when the header names no charset, which corrupts Vietnamese. See
  `WebServer.body()`.
- **Wake with `setTurnScreenOn`.** A wake lock with `ACQUIRE_CAUSES_WAKEUP` is ignored
  by the firmware. `GuardService.wake()` starts `LauncherActivity` with `EXTRA_WAKE`, and
  the activity asks for the screen itself.
- **Turn the screen off with `GLOBAL_ACTION_LOCK_SCREEN`.** A TV has no lock screen, so
  this action puts the box to sleep. The box keeps Wi‑Fi and the web server still
  answers while asleep.
- **Never run `adb root`.** On this firmware it stops the ADB service until the box is
  rebooted.
- **Only pass a rebuilt URL to an intent.** `youtubeId()` extracts the 11-character
  video id and rebuilds a standard YouTube link, so pasted text never reaches the TV
  directly.

## Known limits

- On a phone without the box's certificate the admin page uses unencrypted HTTP; the PIN and
  token then travel in the clear on the local network. The certificate itself is also downloaded
  over HTTP, so install it on a network you trust.
- Firefox on Android does not use certificates installed by the user, so it stays on HTTP.
- Login tokens do not expire; they are revoked only when the PIN changes.
- The app does not filter content inside individual apps.
- `kidstv.local` does not resolve on phones older than Android 12; those need the QR
  code or a static IP on the box. Two boxes on one network would both claim the name.
- A first install needs a computer and `adb`, because disabling the stock launcher can
  only be done from a shell.
- After a voice message the child returns to the same place in the app. If they pressed Home
  during the message, the app is launched again and may open on its own start page.
- The app can only change the box's own volume. If the box sends sound at a fixed level over
  HDMI, a voice message is as loud as the TV or soundbar is set.
- Whether a streaming app pauses and continues by itself depends on that app. Unit tests
  cannot show it; try it on a box.

## Conventions

- Commits follow conventional commits (`feat:`, `fix:`, `docs:`).
- Do not commit `local.properties`, build directories, or backups taken from a device
  (`device-backup/` is already in `.gitignore`).
