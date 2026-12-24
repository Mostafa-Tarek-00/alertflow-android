# AlertFlow

**AlertFlow** is a 100% free, open-source (**GPL-3.0**), offline, ad-free Android alert and automation app (Android 8.0–16 / API 26–36) built with **Kotlin + Jetpack Compose (Material 3)**.

It monitors **Multi-SIM / eSIM Cellular Signal, VoLTE, VoWiFi (Wi-Fi Calling), Wi-Fi, Airplane Mode, and Battery Level / Charging** with compound **AND / OR** rules, flexible audio looping and volume restoration, lock-screen one-tap silencing without unlocking, and first-class integration with [**GSConnect Call Alerts**](https://github.com/Mostafa-Tarek-00/gsconnect-call-alerts) on Linux GNOME.

> العربية؟ اقرأ النسخة العربية في [README.ar.md](README.ar.md).  
> Architecture notes and diagrams: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

---

## Privacy First — 100% Offline

- **Zero `INTERNET` permission** in `AndroidManifest.xml`.
- Zero analytics, zero ads, zero paywalls, zero cloud accounts.
- All rules, settings, and event history stay strictly on your device (with portable JSON Export / Import).
- Alerts are saved in two copies on the device. If one file is damaged, the other one is restored automatically.

---

## Creating an Alert

1. Tap **New alert** and pick a common one (battery low, signal lost, important message...) or **Build your own**.
2. Set your own limit. A battery alert works at any percentage: type it, drag it, or step it by one (19% instead of 20%, 75% instead of 80%).
3. Choose the sound: any of the phone's own **ringtones**, **alarm sounds**, or **notification sounds**, or **your own audio file**. Tapping a sound plays it.
4. Tap **Test** to hear and see the alert, then **Save**. An alert without a name is named after its conditions.

---

## Key Features

### 1. Multi-SIM Connectivity, VoLTE, VoWiFi, Wi-Fi & Airplane Mode
- Targets **SIM 1**, **SIM 2**, **eSIM**, **Any Active SIM**, **All Active SIMs**, or a specific subscription via `SubscriptionManager` + per-subscription `TelephonyManager` (`TelephonyCallback` on API 31+, `PhoneStateListener` fallback on API 26–30).
- Build **single or compound nested AND / OR** rules across:
  - **Cellular Signal:** In Service, Out of Service, Emergency Only, No Signal, Radio Off, Unavailable (any loss), or Minimum Signal Bars.
  - **VoLTE:** Active / Inactive (including combinations like *Cellular In Service AND VoLTE Inactive*, or *Cellular + VoLTE both unavailable*).
  - **Wi-Fi Calling (VoWiFi):** Active / Inactive (including *Cellular + VoLTE + VoWiFi all active*, *Cellular AND VoWiFi both unavailable*, or *Signal lost regardless of VoWiFi*).
  - **Wi-Fi:** Enabled / Disabled / Connected / Disconnected (with a strictly opt-in network name filter, see [Optional Permissions](#optional-permissions)).
  - **Airplane Mode:** ON / OFF.
- **Live Diagnostics Dashboard:** Displays real-time per-SIM service state, signal strength, Voice/Data RAT, VoLTE/VoWiFi status with explicit detection source & confidence, Wi-Fi, Airplane Mode, and Battery telemetry.

### 2. Battery Level, Temperature & Charging Rules
- Trigger on **discharging**, **charging**, or **either** at any percentage (`<=`, `>=`, `==`, `1%–100%`), **battery temperature (`°C`)** (e.g. overheating `>= 42°C`), plus charger plugged / unplugged / full.
- Built-in **hysteresis & one-shot guard** prevents repeated spam while cleanly re-arming once the battery crosses back past the hysteresis margin or changes charging state.

### 3. Extensible Plugins: VIP App Notifications, Bluetooth & Quiet Hours / Schedules
- **VIP App Notifications (opt-in Notification Access):** Ring continuously on priority WhatsApp, Telegram, SMS, or Gmail senders/keywords with include/exclude filtering and automatic self-package loop prevention.
- **Bluetooth Trigger (opt-in `BLUETOOTH_CONNECT`):** Alert when headsets, wearables, or car kits connect/disconnect or Bluetooth turns off.
- **Quiet Hours & Time Windows:** Per-rule Quiet Hours (same-day or overnight, e.g. `23:00–07:00`, silence audio only or suppress all) plus composable `TimeWindowCondition` blocks inside any AND/OR tree.
- **Quick Settings Tile:** One-tap tile in the Android notification shade to silence active alerts (even from the lock screen) or toggle background monitoring.

### 4. Flexible Audio, In-Call Guard, Lock-Screen Silencing & Linked Restore Rules
- **Sound sources:** Any ringtone, alarm sound, or notification sound that ships with the phone, the phone's current default for each, or any local audio file (`ACTION_OPEN_DOCUMENT`). If the chosen sound is later deleted, the phone default plays instead of nothing.
- **Playback modes & protection:** Continuous Loop until Stopped (with **Max Ring Timeout** safety cap), Repeat N Times, Play Once, or Silent, plus optional **Gradual Volume Ramp (Crescendo)** and **Force Loudspeaker Routing**.
- **In-Call Guard:** A phone call silences a ringing alert, and the alert rings again a few seconds after the call ends. Alerts that start during a call wait for its end too. Each alert can also vibrate once during the call, or ring regardless. Requires the Phone permission; calls made inside other apps (VoIP) are not detected.
- **Audio stream & safe volume restore:** Alarm (can bypass Silent / DND if opted in), Ringtone, or Media stream, with optional temporary volume override that automatically restores the original level (including crash recovery).
- **Lock-screen friendly Stop (no unlock required):**
  - **Swipe-to-Stop (`deleteIntent`):** Swiping away the alert notification immediately silences any looping sound.
  - **Direct `Stop` button (`VISIBILITY_PUBLIC`):** Stops audio and cancels the notification (also clearing the mirrored desktop alert over GSConnect).
  - **Per-rule opt-in Lock-Screen Full-Screen Alert Card:** Large single-tap **STOP ALERT** button over the lock screen.
- **Linked Restore / Auto-Stop Rules:** A restore rule (e.g. *SIM 1 — Signal Restored*) automatically cancels linked alert loops, clears their notifications, resets runtime state cleanly (eliminating stuck silence flags), and optionally plays a short restore chime.

### 5. Built for `GSConnect Call Alerts` on Linux
- **Dual-channel isolation:** The background monitoring Foreground Service runs on a silent ongoing channel (ignored by KDE Connect), while every triggered alert posts on a high-priority **clearable (`setOngoing(false)`), `VISIBILITY_PUBLIC`** channel so KDE Connect forwards it reliably.
- **Cancel-before-post:** Always clears any prior ID before posting a fresh alert so neither Android nor KDE Connect blocks repeat notifications.
- **Airplane Mode / Wi-Fi Bounce Fix:** Per-rule Airplane Mode delay + **"Re-notify once Wi-Fi reconnects"** cleanly re-posts the clearable alert as soon as Wi-Fi recovers after an Airplane Mode toggle.
- **Clean `": "` Title Safety:** Automatically sanitizes titles so GSConnect's `<AndroidTitle>: <AndroidText>` parsing stays accurate.

---

## Optional Permissions

Each of these is requested only from the feature that needs it.

| Permission | Needed for |
|---|---|
| Location, then "Allow all the time" (`ACCESS_FINE_LOCATION`, `ACCESS_BACKGROUND_LOCATION`) | Matching a Wi-Fi network **by name**. Android treats the name as location data and hides it from apps in the background otherwise. AlertFlow never reads your position. |
| Notification access | Alerts for messages from other apps |
| Nearby devices (`BLUETOOTH_CONNECT`) | Bluetooth alerts |

---

## Android VoLTE / VoWiFi API Transparency

Android restricts direct IMS registration callbacks (`ImsMmTelManager.registerImsRegistrationCallback`) and `NET_CAPABILITY_IMS` to privileged system or carrier apps. AlertFlow handles this honestly with two tiers:

| Tier | Permissions Required | What It Reads | Behavior When OEM Restricts IMS |
|---|---|---|---|
| **Tier 1: Standard Mode** *(Default)* | `READ_PHONE_STATE`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `POST_NOTIFICATIONS` | `ServiceState.getNetworkRegistrationInfoList()` (WLAN/IWLAN & PS voice entries on API 30+), `TelephonyManager.voiceNetworkType` / `dataNetworkType`, signal bars, and read-only setting hints | Explicitly reports **`UNKNOWN`** with source/confidence instead of guessing — avoiding false alarms |
| **Tier 2: Enhanced IMS Mode** *(Optional)* | Optional local **Shizuku** (Wireless Debugging, zero root) | Live per-slot IMS registration via `dumpsys ims`, completed from `dumpsys telephony.registry` where the first is missing, over a lightweight Shizuku UserService | Reports exact **`EXACT_IMS`** VoLTE (`WWAN`) and VoWiFi (`WLAN/IWLAN`) registration states |

---

## Building & Testing

```bash
# Run pure-Kotlin JVM unit tests (rule evaluator, AND/OR logic, battery hysteresis,
# state machine, Wi-Fi bounce re-notify, linked restore, timed wake-ups, alert drafts,
# Shizuku IMS parser, JSON codec):
./gradlew testDebugUnitTest

# Run Android Lint:
./gradlew lintDebug

# Build debug APK (signed with Android debug key for immediate local testing):
./gradlew assembleDebug

# Build R8-minified release APK (add local keystore.properties to sign for distribution):
./gradlew assembleRelease
```

### Signing Local Release Builds (Optional)

Create a local `keystore.properties` file in the project root (already excluded in `.gitignore`):

```properties
storeFile=release.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=alertflow
keyPassword=YOUR_KEY_PASSWORD
```

Then run `./gradlew assembleRelease` to build a signed, R8-shrunk APK under `app/build/outputs/apk/release/`.

---

## License

GNU General Public License v3.0 — see [LICENSE](LICENSE).
