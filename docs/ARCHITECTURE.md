# AlertFlow Architecture

AlertFlow follows a strict layered architecture designed for fast pure-JVM unit testing, zero framework coupling in the rule engine, and plugin-style extensibility for future trigger domains (e.g., VIP App Notifications, Bluetooth, Schedules).

## Layer Overview

```mermaid
flowchart TD
    UI["ui/ (Jetpack Compose Material 3 + LockScreenAlertActivity)"]
    VM["MainViewModel"]
    SVC["service/ (MonitoringService, AlertCoordinator, AlertNotificationManager, BootReceiver)"]
    AUD["audio/ (AlertAudioPlayer, VolumeRestoreGuard, VibrationController)"]
    MON["monitor/ (DeviceStateAggregator, TelephonyMonitor, ImsProbe, WifiMonitor, AirplaneModeMonitor, BatteryMonitor)"]
    DOM["domain/ (Pure Kotlin — Zero android.* imports)"]
    DATA["data/ (AppSettingsRepository, RuleRepository, EventLogRepository)"]

    UI --> VM --> SVC
    SVC --> DOM
    SVC --> AUD
    SVC --> DATA
    MON --> SVC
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

## Extensible Trigger Plugin Design

Every condition implements the `@Serializable sealed interface Condition` and registers a `ConditionPlugin<T>` inside `TriggerPluginRegistry`. Adding a new trigger category (such as a `NotificationListenerService`-based VIP message trigger, Bluetooth device matcher, or time schedule) requires only:
1. A new `@Serializable` `Condition` subtype and snapshot field.
2. A `ConditionPlugin` registered in `TriggerPluginRegistry`.
3. A reactive monitor feeding `DeviceStateAggregator`.
4. An editor card branch in `ConditionEditorComponents`.

Core evaluation, state transitions, audio/volume recovery, notifications, and JSON Export/Import require no architectural changes.

## Dual-Channel Notification & GSConnect Pipeline

1. **`alertflow_monitor_service` (Low Importance, Silent, Ongoing):** Keeps `MonitoringService` alive (`foregroundServiceType="specialUse"` on API 34+). Because `setOngoing(true)` is set, KDE Connect ignores it.
2. **`alertflow_alerts` (High Importance, `VISIBILITY_PUBLIC`, Clearable `setOngoing(false)`):** Every triggered alert cancels any prior notification ID first, posts a clearable notification with `deleteIntent` (Swipe-to-Stop) and `Stop` action, and optionally refreshes once Wi-Fi validates after an Airplane Mode bounce.
