package io.github.mostafatarek00.alertflow.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import android.os.PowerManager

/**
 * Keeps timed rule checks on time while the phone sleeps. A coroutine `delay()` stops counting when
 * the CPU does, so short waits hold a wake lock and long ones use an alarm.
 */
class EvaluationWakeups(private val context: Context) {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val wakeLock = (context.getSystemService(Context.POWER_SERVICE) as PowerManager)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AlertFlow:evaluation")
        .apply { setReferenceCounted(false) }
    private var alarmAtMs: Long? = null

    /** Covers one evaluation and the handover to the audio player. */
    fun holdForEvaluation() {
        runCatching { wakeLock.acquire(EVALUATION_MS) }
    }

    /** Prepares for the next check at [atMs], or lets the phone sleep when there is none. */
    fun schedule(atMs: Long?, nowMs: Long, keepAwake: Boolean) {
        val waitMs = atMs?.minus(nowMs)
        if (waitMs != null && waitMs <= SHORT_WAIT_MS) {
            cancelAlarm()
            runCatching { wakeLock.acquire(waitMs.coerceAtLeast(0L) + EVALUATION_MS) }
            return
        }
        if (atMs == null) cancelAlarm() else setAlarm(atMs)
        if (!keepAwake) releaseWakeLock()
    }

    fun onAlarmFired() {
        alarmAtMs = null
        holdForEvaluation()
    }

    fun cancel() {
        cancelAlarm()
        releaseWakeLock()
    }

    private fun setAlarm(atMs: Long) {
        if (alarmAtMs == atMs) return
        val exactAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        runCatching {
            if (exactAllowed) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, alarmIntent())
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, alarmIntent())
            }
            alarmAtMs = atMs
        }
    }

    private fun cancelAlarm() {
        if (alarmAtMs == null) return
        alarmAtMs = null
        runCatching { alarmManager.cancel(alarmIntent()) }
    }

    private fun releaseWakeLock() {
        if (wakeLock.isHeld) runCatching { wakeLock.release() }
    }

    private fun alarmIntent(): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_EVALUATE,
        AlertActionReceiver.evaluateIntent(context),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private companion object {
        const val REQUEST_EVALUATE = 200
        const val EVALUATION_MS = 10_000L

        /** Long enough for every delay and re-arm time, which are capped at 60 seconds. */
        const val SHORT_WAIT_MS = 65_000L
    }
}
