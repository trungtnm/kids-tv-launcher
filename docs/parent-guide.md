# Kids TV Launcher: parent guide

[Back to the project README](../README.md) | [Tiếng Việt](../README.vi.md)

Turn the Android TV box in your children's room into a safe TV: the kids only see the
apps you allow, the TV locks itself when their time is up, and you control everything
from your phone.

No root, no account, no outside service. Everything runs on the box itself and only
inside your home Wi‑Fi network.

## Screenshots

**On the TV** (captured from a real box)

| Home screen of a profile | Apps outside the list are locked |
|---|---|
| ![Home screen](screenshots/en/tv-home.jpg) | ![Locked app](screenshots/en/tv-app-locked.jpg) |

| Bedtime | Entering the parent PIN |
|---|---|
| ![Bedtime](screenshots/en/tv-bedtime.jpg) | ![PIN entry](screenshots/en/tv-pin.jpg) |

**On the phone** (the admin page rendered with sample data)

| Control | Manage | Reports |
|---|---|---|
| <img src="screenshots/en/web-control.png" width="260" alt="Control tab"> | <img src="screenshots/en/web-manage.png" width="260" alt="Manage tab"> | <img src="screenshots/en/web-report.png" width="260" alt="Reports tab"> |

## What it does

**For the kids**

- A simple home screen with only their apps, no ads and no content suggestions.
- One profile per child, each with its own app list, daily minutes and bedtime.
- When time is up or bedtime arrives, the TV shows a gentle message instead of going
  dark without warning.

**For the parents**

- Every app outside the list, including Settings and the app store, needs the PIN.
- Control from your phone: pause the TV, grant extra time, close the running app, launch
  an app, play a YouTube video, set a sleep timer, turn the TV off and wake it again.
- Send a voice message: record it on your phone, and the TV pauses and plays it.
- See what was watched today and for how long, plus a chart of the last 7 days.
- Vietnamese and English, on both the TV and the phone.

## What you need

- An Android TV box running Android 9 or newer.
- A phone on the same home Wi‑Fi network as the box.
- Someone comfortable with a computer to install the app on the box. This is done once
  and takes about 15 minutes.

## Setup

**1. Have the app installed on the box**

Send the person helping you a link to the
[development guide](../DEVELOPMENT.md#first-install-on-a-box). It has every step and the
install file. When they are done, the TV shows the "Create a parent PIN" screen.

**2. Create the PIN**

Use the remote to enter 4 to 8 digits, press OK, then enter them once more. Keep this
code away from the kids.

**3. Open the admin page on your phone**

On the TV, choose "Parents" and enter the PIN: a QR code appears at the top of the
screen. Scan it with your phone camera, then enter the PIN on the phone. On an iPhone,
tap Share → "Add to Home Screen" to get an icon like a regular app. From then on, open
that icon; there is no need to scan again.

**4. Set up each child**

Open the **Manage** tab, pick a profile, then set the name, minutes per day and bedtime,
and switch on the apps that child may use. Tap "Save changes".

To change the language, scroll to the bottom of the **Manage** tab and pick "Tiếng Việt"
or "English". The choice applies to the TV screens and the admin page.

### Also recommended

- **Block adult sites** in every app. Ask the person installing the app to turn on the
  family filter while they are at it.
- **Remove browsers, file downloaders and unknown app stores** from the box, because
  they are a way to reach unsuitable content.
- **Use a kids profile inside YouTube** if your child is young. This app controls which
  apps can be opened and for how long; it does not filter what is inside each app.

### Record voice messages straight from the microphone

Browsers only allow the microphone when the phone trusts the connection to the TV. Install the
TV's certificate **once on each phone** (about 2 minutes). After that the admin page opens at
`https://kidstv.local:8766` by itself, also from an old bookmark, with no warning page.

On your phone, open the **Control** tab, find "Voice message to the TV" and tap **Show me
how**. You can also go straight to `http://kidstv.local:8765/trust`.

**iPhone, iPad** (use Safari)

1. Tap **Download the TV's certificate**, then **Allow**.
2. Open **Settings**, tap **Profile Downloaded** near the top, then **Install** and enter the
   passcode. If it is not there, go to **General → VPN & Device Management**.
3. Go to **General → About**, scroll to the bottom and tap **Certificate Trust Settings**.
4. Turn on the switch next to **Kids TV**, then tap **Continue**. Do not skip this step.
5. Go back to Safari and tap **Check and open the admin page**.

**Android** (use Chrome)

1. Tap **Download the TV's certificate** to save the file `kidstv-ca.crt`. If Chrome says the
   file can't be downloaded securely, choose **Keep**. If the phone says it must be installed in
   Settings, tap **Close**.
2. Open **Settings** and search for **CA certificate**. The path is usually **Security &
   privacy → More security settings → Encryption & credentials → Install a certificate → CA
   certificate**; names differ a little between brands.
3. Tap **Install anyway**, then pick `kidstv-ca.crt` in Downloads.
4. Go back to Chrome and tap **Check and open the admin page**.

Then enter the PIN once more, because this is a new address. If you had the page on your home
screen, delete the old icon and add it again from the new address. The first time you record,
the browser asks for the microphone; choose **Allow**.

The TV made this certificate itself. It is limited to the TV on your home network and cannot be
used for any website on the Internet. Android may show "Network may be monitored"; it says this
for every certificate you install yourself. To undo this, remove the certificate in the phone's
settings. Phones without the certificate keep working as before, at `http://kidstv.local:8765`.

### Keep the admin page address fixed

The admin page has an address that never changes: **`http://kidstv.local:8765`**. When
you scan the QR code, your phone moves to this address by itself if it can use it; just
bookmark the page or add it to your home screen, and open that next time.

The address works on iPhone, iPad, Mac and Android 12 or newer phones. If the address
bar still shows numbers such as `192.168.1.18` after scanning, your phone does not
support it. You then have two options: scan the QR code again whenever the bookmark
stops working, or set a static IP on the box once with the steps below.

<details>
<summary>Set a static IP on the box (only needed for older Android phones)</summary>

1. On the TV, choose "Parents", enter the PIN, then open **Settings** → **Network &
   Internet**.
2. Choose the connected Wi‑Fi network. Note the "IP address" line, which looks like
   `192.168.1.18`.
3. Scroll down to **IP settings** → **Static**, then enter in turn:

   | Screen | What to enter |
   |---|---|
   | IP address | Keep the first three numbers of the address from step 2 and change the last one to `200`. Example: `192.168.1.200` |
   | Gateway | Keep the value the TV suggests, usually `192.168.1.1` |
   | Network prefix length | Keep `24` |
   | DNS 1 | Same as the gateway, for example `192.168.1.1` |
   | DNS 2 | `1.1.1.3` |

4. Go back to the home screen and choose "Lock again".
5. On your phone, open `http://192.168.1.200:8765` (use the address you just set), enter
   the PIN, then bookmark the page or add it to your home screen.

A few notes:

- Pick a high last number such as `200` so it does not clash with another device at
  home. If the box loses its connection afterwards, repeat the steps with a different
  number, or choose **DHCP** to go back to how it was.
- The setting belongs to the current Wi‑Fi network. If you replace the router or rename
  the network, set it again.
- If you are comfortable with your router, the alternative is to reserve an address for
  the box in the router's admin page (often called "Static DHCP" or "Address
  reservation"). Nothing changes on the box in that case.

</details>

## Everyday use

### On the TV

- **Switch profile:** choose the round picture at the top right, then pick who is
  watching.
- **Parent mode:** choose "Parents" and enter the PIN. Every app is unlocked for
  15 minutes and the time does not count against the child. Choose "Lock again" when you
  are done.
- **When the TV is locked:** choose "Parent unlock", enter the PIN, then grant 15, 30 or
  60 more minutes.

### On the phone

| Tab | Use it to |
|---|---|
| **Control** | Pause the TV, grant extra time, close or launch an app, play a YouTube link, send a voice message, switch who is watching, set a sleep timer, turn the TV off or wake it |
| **Manage** | Edit each child's profile, choose allowed apps, change the PIN, change the language |
| **Reports** | See what was watched today and the viewing time over 7 days |

A few tips:

- **Play a YouTube video:** in the YouTube app on your phone, tap Share → Copy link,
  paste it into "Paste a YouTube link" and tap "Play".
- **Sleep timer and "Turn TV off now":** the TV closes the running app, turns the screen
  off and stops viewing. A child who turns it back on sees the paused screen until you tap
  "Resume" on your phone or unlock it with the PIN on the TV.
- **Voice message:** tap "Tap to record", speak for up to 60 seconds, then tap "Send to the
  TV". Without the [TV's certificate](#record-voice-messages-straight-from-the-microphone) on
  your phone, tap "Record" instead, listen to it, then tap "Play on the TV". The TV pauses, turns the volume up for the message and back again
  afterwards, then shows the child a "Keep watching" button 30 seconds later. If nobody
  presses it within 3 minutes, the TV turns off and viewing stops. If "Record" does
  not open a recorder (common on iPhone), install the certificate, or tap "Choose a file or take a video" and take a
  short video: the TV plays only its sound.
- **Lock profile switching:** turn on "Switching profiles on the TV needs the PIN" in
  the Manage tab so a younger child cannot move to an older sibling's profile.

## FAQ

**What if I forget the PIN?**
The app has to be removed and installed again; ask the person who installed it. The PIN
and all profiles are erased and you set everything up from scratch.

**My phone cannot open the admin page.**
Check that the phone is on the home Wi‑Fi, not mobile data. If that is not it, the box's
IP address may have changed; scan the QR code on the TV again and save the bookmark
again. See also [Keep the admin page address fixed](#keep-the-admin-page-address-fixed).

**Can I control it when I am away from home?**
No. The admin page only works while the phone is on the same Wi‑Fi network as the box.

**I tapped "Wake TV" but the TV screen stays dark.**
The button wakes the box. Whether the TV itself turns on depends on its HDMI‑CEC
feature; if it does not, turn the TV on with its own remote.

**Can a child get around it?**
For young children this is a solid barrier. An older, tech-savvy child could still
factory-reset the box with its hardware button, which erases the whole setup.

**Does updating the app lose my data?**
No. A new version keeps the PIN, profiles and viewing time.

**How do I remove the app?**
Ask the person who installed it to follow "Uninstall" in the
[development guide](../DEVELOPMENT.md#uninstall). The box returns to Google's original home
screen.

## Safety notes

- The admin page only encrypts its connection on phones that have the
  [TV's certificate](#record-voice-messages-straight-from-the-microphone), so use it only on
  your home network. Do not expose ports 8765 and 8766 to the Internet.

## For developers

Building from source, the architecture and the API are covered in
[DEVELOPMENT.md](../DEVELOPMENT.md).
