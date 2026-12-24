# AlertFlow Architecture

AlertFlow follows a strict layered architecture designed for fast pure-JVM unit testing, zero framework coupling in the rule engine, clear separation between reusable utilities/helpers/components, and plugin-style extensibility for trigger domains (connectivity, battery, app notifications, Bluetooth, schedules).

## Package Layout

```text
io.github.mostafatarek00.alertflow/
├── utils/       # AtomicFileStore, DocumentIoUtils (bounded async SAF I/O), PermissionUtils, TimeFormatUtils
├── helpers/     # SystemSettingsHelper, RuleDisplayHelper, DiagnosticDisplayHelper, TemplateDisplayHelper
├── domain/      # Pure Kotlin (zero android.* imports -> fast JVM unit tests)
│   ├── model/   # DeviceSnapshot, SimSnapshot, TriStateCapability, Condition, Rule, RuleRuntimeState
│   ├── engine/  # RuleStateMachine, ConditionEvaluator, SimMatcher, BatteryHysteresis, ScheduleEvaluator, NotificationMatcher, TemplateFormatter, ShizukuImsParser
│   ├── plugin/  # TriggerPluginRegistry, BuiltinTemplates, RuleDraft (an alert being edited, with the alerts created alongside it)
│   └── codec/   # RuleBundleCodec (schema validation, nesting depth & URI scheme hardening)
├── data/        # AppSettingsRepository (DataStore), RuleRepository, RuleFileStore (rules file + backup copy), EventLogRepository
├── monitor/     # DeviceStateAggregator, TelephonyMonitor, ImsProbe, ShizukuImsProbe, ImsDumpUserService, WifiMonitor, AirplaneModeMonitor, BatteryMonitor, BluetoothMonitor, NotificationObserverStore
├── audio/       # AlertAudioPlayer (token-guarded, mutex-serialized), CallGate, AlertSoundResolver, SystemToneCatalog, TonePreviewPlayer, VolumeRestoreGuard, VibrationController
├── service/     # MonitoringService (specialUse), AlertCoordinator, EvaluationWakeups, AlertNotificationManager, AlertActionReceiver, BootReceiver, AlertFlowNotificationListenerService, AlertFlowTileService
└── ui/
    ├── theme/       # Material 3 Dynamic Color theme
    ├── components/  # CommonControls, LifecycleHelpers, PermissionRequests, RuleCard, PickerSheets, SoundPickerSheet, ThresholdPicker, TimeRangeField, ConditionGroupEditor, ConditionCardEditor, RuleEditorSections, SignalBarsIndicator, OnboardingDialog
    ├── rules/       # RulesScreen, RuleEditorScreen
    ├── diagnostics/ # DiagnosticsScreen
    ├── setup/       # SetupScreen
    ├── settings/    # SettingsAndHistoryScreen
    └── alert/       # LockScreenAlertActivity
```

## Layer Overview

```mermaid
flowchart TD
    UI["ui/ (Screens + ui/components/)"]
    HLP["helpers/ & utils/"]
    VM["MainViewModel"]
    SVC["service/ (MonitoringService, AlertCoordinator, EvaluationWakeups, AlertNotificationManager, BootReceiver)"]
    AUD["audio/ (AlertAudioPlayer, CallGate, AlertSoundResolver, VolumeRestoreGuard, VibrationController)"]
    MON["monitor/ (DeviceStateAggregator, TelephonyMonitor, ImsProbe, WifiMonitor, AirplaneModeMonitor, BatteryMonitor, BluetoothMonitor)"]
    DOM["domain/ (Pure Kotlin — Zero android.* imports)"]
    DATA["data/ (AppSettingsRepository, RuleRepository, EventLogRepository)"]

    UI --> HLP
    UI --> VM --> SVC
    SVC --> DOM
    SVC --> AUD
    SVC --> DATA
    MON --> SVC
    DATA --> HLP
    DATA --> VM
```

## Rule Lifecycle State Machine

```mermaid
stateDiagram-v2
    [*] --> IDLE
    IDLE --> DEBOUNCING: Condition true
    DEBOUNCING --> IDLE: Condition false before delay
    DEBOUNCING --> ACTIVE: Debounce & Airplane delay elapsed\n(Trigger alert + disarm battery hysteresis)
    ACTIVE --> ACKNOWLEDGED: User Swipe-to-Stop / Stop button / Lock-screen Stop
    ACTIVE --> IDLE: Linked Restore Rule fires\n(Cancels audio & notification)
    ACTIVE --> IDLE: Condition clears (resetDebounceSec)
    ACKNOWLEDGED --> IDLE: Condition clears (resetDebounceSec)\n(No stuck silence flag!)
```

Rules that watch a SIM wait until the radio has reported after a reboot, so a phone that is still starting up is not mistaken for an outage. Changing the conditions of a rule restarts its state; renaming it does not.

## Timed Checks While the Phone Sleeps

A coroutine `delay()` stops counting when the CPU sleeps, so `EvaluationWakeups` keeps timed checks on time:

- **Up to 65 seconds** (debounce, Airplane Mode delay, re-arm time): a short partial wake lock.
- **Longer** (time window and quiet hours boundaries): `AlarmManager`. The alarm is exact when the app is exempt from battery optimization, otherwise the system may shift it by a few minutes.

`AlertAudioPlayer` holds its own wake lock for as long as an alert rings, including the pauses between repeats.

## Sound Selection

`SoundConfig.sourceType` selects the category and `systemToneUri` an optional specific phone tone within it. `AlertSoundResolver` turns this into a list of candidates: the chosen sound, the phone default for its category, then any other phone tone. Broken candidates are dropped once and recorded in the event history, so a missing file never means a silent alert.

## Phone Calls

The rule engine ignores calls: an alert triggers as usual, and `CallGate` decides when its sound may play. When a call starts, the player stops and gives back the volume, speaker routing, audio focus, and wake lock. Three seconds after the call ends it starts again with whatever repeats or ringing time it had left. Stopping the alert during the call cancels the rest. Rules set to `ALLOW_PLAYBACK` skip the gate.

## Rules File and Backup

`RuleFileStore` writes every save to `rules_v1.json` and then to `rules_v1.backup.json`, each through a synced temporary file and a rename. On load:

- **Main file valid:** it is used, and the backup is refreshed if it differs.
- **Main file damaged or missing, backup valid:** the backup is used and becomes the main file again.
- **Both damaged:** the list starts empty.

A damaged main file is first copied to `rules_v1.damaged.json`, so the next save cannot destroy it. The app tells the user about both kinds of damage.

## Security & Reliability Guarantees

- **100% Offline:** `android.permission.INTERNET` is never declared (and verified absent in the merged APK).
- **Backup Hardening:** `android:allowBackup="false"` prevents unintentional ADB/cloud backup leaks; backup is strictly user-controlled via JSON Export / Import.
- **Import Validation:** `DocumentIoUtils` enforces a 2 MiB read cap on `Dispatchers.IO`; `RuleBundleCodec` enforces rule count, string length, and condition nesting depth bounds and restricts sound URIs to `content://` / `android.resource://`.
- **Battery Efficiency:** Standard Mode telephony monitoring is 100% callback-driven (`TelephonyCallback`) with zero periodic polling; periodic polling runs only when optional Shizuku Enhanced IMS Mode is active.
- **Dual-Channel GSConnect Isolation:** `alertflow_monitor_service` (silent ongoing) is skipped by KDE Connect, while `alertflow_alerts` (high-priority, clearable `setOngoing(false)`, `VISIBILITY_PUBLIC`) guarantees reliable delivery and auto-dismiss sync.
