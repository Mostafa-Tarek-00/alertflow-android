# AlertFlow Architecture

AlertFlow follows a strict layered architecture designed for fast pure-JVM unit testing, zero framework coupling in the rule engine, clear separation between reusable utilities/helpers/components, and plugin-style extensibility for future trigger domains (e.g., VIP App Notifications, Bluetooth, Schedules).

## Package Layout

```text
io.github.mostafatarek00.alertflow/
├── utils/       # AtomicFileStore, DocumentIoUtils (bounded async SAF I/O), PermissionUtils, TimeFormatUtils
├── helpers/     # SystemSettingsHelper, RuleDisplayHelper, DiagnosticDisplayHelper
├── domain/      # Pure Kotlin (zero android.* imports -> fast JVM unit tests)
│   ├── model/   # DeviceSnapshot, SimSnapshot, TriStateCapability, Condition, Rule, RuleRuntimeState
│   ├── engine/  # RuleStateMachine, ConditionEvaluator, SimMatcher, BatteryHysteresis, TemplateFormatter, ShizukuImsParser
│   ├── plugin/  # TriggerPluginRegistry, BuiltinTemplates
│   └── codec/   # RuleBundleCodec (schema validation, nesting depth & URI scheme hardening)
├── data/        # AppSettingsRepository (DataStore), RuleRepository, EventLogRepository
├── monitor/     # DeviceStateAggregator, TelephonyMonitor, ImsProbe, ShizukuImsProbe, ImsDumpUserService, WifiMonitor, AirplaneModeMonitor, BatteryMonitor
├── audio/       # AlertAudioPlayer (token-guarded, mutex-serialized), VolumeRestoreGuard, VibrationController
├── service/     # MonitoringService (specialUse), AlertCoordinator, AlertNotificationManager, AlertActionReceiver, BootReceiver
└── ui/
    ├── theme/       # Material 3 Dynamic Color theme
    ├── components/  # CommonControls, LifecycleHelpers, RuleCard, TemplatesDialog, ConditionGroupEditor, ConditionCardEditor, RuleEditorSections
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
    SVC["service/ (MonitoringService, AlertCoordinator, AlertNotificationManager, BootReceiver)"]
    AUD["audio/ (AlertAudioPlayer, VolumeRestoreGuard, VibrationController)"]
    MON["monitor/ (DeviceStateAggregator, TelephonyMonitor, ImsProbe, WifiMonitor, AirplaneModeMonitor, BatteryMonitor)"]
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

## Security & Reliability Guarantees

- **100% Offline:** `android.permission.INTERNET` is never declared (and verified absent in the merged APK).
- **Backup Hardening:** `android:allowBackup="false"` prevents unintentional ADB/cloud backup leaks; backup is strictly user-controlled via JSON Export / Import.
- **Import Validation:** `DocumentIoUtils` enforces a 2 MiB read cap on `Dispatchers.IO`; `RuleBundleCodec` enforces rule count, string length, and condition nesting depth bounds and restricts custom audio URIs to `content://` / `android.resource://`.
- **Battery Efficiency:** Standard Mode telephony monitoring is 100% callback-driven (`TelephonyCallback`) with zero periodic polling; periodic polling runs only when optional Shizuku Enhanced IMS Mode is active.
- **Dual-Channel GSConnect Isolation:** `alertflow_monitor_service` (silent ongoing) is skipped by KDE Connect, while `alertflow_alerts` (high-priority, clearable `setOngoing(false)`, `VISIBILITY_PUBLIC`) guarantees reliable delivery and auto-dismiss sync.
