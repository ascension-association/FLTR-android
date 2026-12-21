# FLTR for Android

The companion app for [FLTR-appliance](https://github.com/ascension-association/FLTR-appliance):
see each family member's screen time at a glance, pause, grant extra time, set daily allowances,
and choose which devices belong to whom, all from your phone on your home Wi-Fi.

## What it does

| Tab                     | What you can do                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                               |
| ----------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **Family**              | Whether the home is protected, and a button to pause all internet for the whole home. Requests from FLTR's page to let in, and the newest alerts: tap one for its details or to clear it, swipe it away, or see all of them in Blocked. One card per person with a ring showing today's time left, pause/resume and +15 min; shared devices such as the TV below them. Add people.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                            |
| **Person** (tap a card) | Pause until the daily reset, extra time (+15m … +2h, or take some back), daily time (the switch fills in 2 hours a day, and off means no limit, 24 h; 0–24 h in 15-min steps, or FLTR's default; every day, weekends apart or day by day with FLTR 0.4.10), bedtime (the switch fills in 9 PM to 6 AM; every night, weekends apart or night by night, with nights off, with FLTR 0.4.10; tapping a day or night chip opens it to change), a sign-in PIN for FLTR's page, devices (add from what FLTR has seen or by MAC/IP; `rules.txt` devices are shown locked), recent blocks.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                             |
| **Devices**             | Everything FLTR has seen on the network, with its software label, last site, and owner. Tap to assign it to a person (by MAC or IP), to mark it as a smart home device (no limits, locked to its usual sites after a week, with an alert if something poses as it; FLTR 0.3.12; marked _Kept to its usual sites_ while FLTR keeps it to the addresses it looks up after it tried to reach many, FLTR 0.4.11) or a shared one such as the living room TV (a bedtime and limits of its own, listed under Shared devices in Family; FLTR 0.3.12), or to remove a guest's device that came by once.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                               |
| **Metrics**             | Each person's time by kind of app (games, video sites, social media ...) for today or the last 7 days (tap a kind of app for all its apps), the most looked-up sites (FLTR 0.3.11), smart home devices apart from the unassigned ones, how many sites are blocked by category, internet use, and an on-demand speed test of the home internet run from the appliance. Needs FLTR 0.3.3.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                       |
| **Blocked**             | Blocks, settings changes, bedtime tries and protection alerts by day, filtered at the top by person and by type (a block list category such as adult content, screen time, settings changes, FLTR's own alerts, including a device that tried to reach many addresses, whose details offer _That was expected_ and, for a device FLTR keeps to its usual sites, _Let it reach any site_ after the phone's unlock, and a risky connection (FLTR 0.4.12: a password sent without encryption, a known exploit pattern or a machine-made site name; FLTR 0.4.13: a fingerprint of known unwanted software or a security testing tool, with what it looks like), whose _That was expected_ stops that alert for those sites on the device, and a smart home device that sent far more than usual (FLTR 0.4.14, with how much and where most of it went), whose details offer _That was expected_, which takes that much as usual for it, and _Block it from the internet_), and an alert of a kind this app doesn't know yet, shown as _New kind of alert_ with the appliance's own message and a hint to update the app, each a dropdown, with why each block happened (always blocked, out of time, paused, on a block list). The same block on the same device is one line a day, with how many times; its details give the date and list the time of each attempt, oldest first. A person's bedtime tries are one line a night; their details list each try with its device and the sites it looked up (FLTR 0.4.8), and a bedtime notification opens them. A notification for several blocks opens this tab narrowed to their person and type when they share them. Tap a blocked site to allow it on that device only (FLTR 0.3.12) or on every device, and any other alert for its details. |
| **Settings**            | Protection, your router and the app connection's encryption, pairing (_Pair another admin phone_), _Manage FLTR away from home_ (FLTR 0.5.0, arm64 phones), allowed sites, notifications (new devices, online late at night, a device trying to reach many addresses, a risky connection, a smart home device sending far more than usual), sign-in for new devices, _Block malware and trackers_ (on by default with FLTR 0.4.9: OISD Big; off, OISD Small, basic ads only), _Watch for hacked devices_ (on by default with FLTR 0.4.11: an alert when a device tries to reach many internet addresses, and a smart home device that does is kept to its usual sites; with FLTR 0.4.12, risky connections too; with FLTR 0.4.14, a smart home device sending far more than it learned to in its first week), FLTR's time zone and daily reset, appearance, screen time categories, and a Danger Zone above About with _Forget this appliance_ and _Reset for a new owner_.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                   |

It uses every endpoint of the FLTR app API v1 (`docs/API.md` upstream).

### Pairing and security

- Pair with _Find my FLTR appliance_, which finds a new appliance on the home network and pairs with it, or by scanning the QR code from `ramekin logs fltr` (in-app scanner, no Google Play Services needed), by pasting the `fltr://pair?…` link, or by scanning with the phone's camera app (the app handles `fltr://pair`). Links that come from outside the app ask for confirmation first.
- _Find my FLTR appliance_ pairs only within 72 hours of the appliance's setup (FLTR 0.4.2 and later). After that it says pairing has closed and how to reset the appliance for a fresh start; an appliance already paired with another phone points to _Pair another admin phone_ on that phone.
- _Pair another admin phone_ (Settings → Pairing) shows this phone's pairing QR code, for another parent's phone to scan, after the phone's own unlock (fingerprint or PIN). The dialog is kept out of screenshots and the recent apps screen. Every paired phone shares the one token, so removing one phone means unpairing them all (`-unpair` on the appliance).
- The app checks the pairing by calling `/api/v1/status` before saving it.
- TLS trusts **only** the paired certificate's public key (SHA-256 SPKI pin) and skips host name
  checks, as the API requires. There is no trust-all fallback.
- The URL, token and pin are encrypted with an AES-GCM key held in the Android Keystore. Backups
  are disabled, so the token never leaves the phone.
- Off the home network (or on a 403) the app says "Connect to your home Wi-Fi"; it tells mobile
  data apart from an unreachable appliance. A 401 leads you to pair again.
- _Manage FLTR away from home_ (Settings, with FLTR 0.5.0) is turned on at home. The app makes a libp2p key for the phone, keeps it encrypted with the pairing, and registers the phone's peer ID with the appliance (`PUT /remote/phones/{peer_id}`). Away from home, or when the home network can't reach the appliance, requests go through `fltr-away` (`libfltraway.so`), a helper built from FLTR-appliance's `cmd/fltr-away` in plain Go. It gets the key on its standard input, listens on a loopback port, and carries each connection to the appliance over libp2p, through FLTR's relays or directly once hole punching works. The app's TLS runs inside it, with the same pin and token, so the relays see only encrypted traffic. The helper runs only while the app needs it, and exits after 5 idle minutes. The background alert check uses it too, so alerts arrive away from home. The way that worked last is tried first.

### How changes map to the API

`PUT /users/{name}` replaces all of a person's app settings, so the app always sends the
allowance and the full list of app-managed devices together. Adding several devices is one PUT.
For a person who only exists in `rules.txt`, device changes send no allowance, so the
`rules.txt` allowance keeps applying. A device assigned to a new person is removed from the
previous person's app settings first. While the app is open it polls status and users every
30 seconds, as the API recommends.

## Design

- **Artwork:** the official FLTR astronaut by [Catalyst Vibes](https://catalystvibes.com/)
  (`branding/fltr-astronaut.svg`). `tools/svg2vector.py` turns it into the in-app illustration,
  the adaptive launcher icon and the Android 13+ themed (monochrome) icon. After changing the
  SVG, run `python3 tools/svg2vector.py`. Never edit the generated drawables by hand.
- **Palette:** the "Soft Relief" theme, in light and dark: neumorphism, kept accessible. In light
  mode cards share the cool-grey canvas `#E7EAF0` and are pressed out of it by a paired white
  highlight and soft shadow (a plain drop shadow before Android 9). In dark mode (`#1D1E26`) the
  shadows go, and a faint top highlight plus one step of elevation separate the cards. Violet
  `#6440D6` (`#B19CFF` at night) for everyday actions, a violet-to-pink ring for time left,
  apricot `#A9500A` for running low and requests, and red for paused or out of time. Corners are
  22dp on cards and 14dp on buttons. The astronaut keeps its own colours and sits on a cool blue-grey
  tint `#DDE3EE` in the launcher icon, the splash screen and the pairing screen.
- **Type:** [Nunito](https://fonts.google.com/specimen/Nunito) (variable font, bundled; SIL OFL,
  see `branding/Nunito-OFL.txt`).
- **UX patterns:** per-person cards with quick pause and bonus time, people who own several
  devices, and a big daily-time ring.

## Building

Requirements: JDK 17+ (JDK 21 recommended) and the Android SDK with platform 37.
[Android Studio](https://developer.android.com/studio) includes both. To use the command line:

```sh
export ANDROID_HOME=$HOME/Android/Sdk
sdkmanager --licenses
sdkmanager "platforms;android-37" "build-tools;36.0.0" "platform-tools"

./gradlew testDebugUnitTest      # unit tests
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew installDebug           # onto a connected phone or emulator
```

Building also needs Go: `tools/build-fltr-away.sh` builds `libfltraway.so` for arm64 from the FLTR-appliance commit in `tools/fltr-away.version` (no cgo, no NDK), and `preBuild` runs it. To try an FLTR-appliance change before it's pushed, set `FLTR_APPLIANCE_DIR` to a local checkout.

Library and tool versions are in `gradle/libs.versions.toml` and `gradle/wrapper/gradle-wrapper.properties`, kept current by Renovate. The app is `minSdk 26`, `compileSdk 37.1` and `targetSdk 37`. On Android 17 the app asks for the local-network permission ("Nearby devices"),
which it needs to reach the appliance.

### Trying it without a FLTR appliance

`tools/mock_fltr.py` serves a fake FLTR API (HTTPS, self-signed, sample family) and prints a
pairing link. Pair the emulator with it:

```sh
python3 tools/mock_fltr.py
adb shell am start -a android.intent.action.VIEW -d "'fltr://pair?…'"   # the printed link
```

## Project layout

```
app/src/main/java/org/ascensionassociation/fltr/
  data/        Pairing link parser, pinned TLS, API client, models, Keystore storage
  ui/          ViewModel, navigation, theme, components, and one package per screen
  util/        Formatting helpers
app/src/test/  Pairing, API (against a real HTTPS server with a self-signed cert), formatting
branding/      Logo SVG and font license
tools/         svg2vector.py, mock_fltr.py, build-fltr-away.sh and fltr-away.version
```

## License

Mozilla Public License 2.0, like FLTR itself. The FLTR logo and artwork are not covered by the
MPL. They belong to the FLTR project, from Catalyst Vibes.
