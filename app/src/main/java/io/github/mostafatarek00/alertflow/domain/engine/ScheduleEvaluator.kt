package io.github.mostafatarek00.alertflow.domain.engine

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Pure time-window & quiet-hours evaluator supporting same-day ranges (08:00..22:00)
 * and overnight ranges (23:00..07:00) with optional ISO day-of-week filtering (1=Mon..7=Sun).
 */
object ScheduleEvaluator {

    fun isInsideWindow(
        epochMs: Long,
        startMinutesOfDay: Int,
        endMinutesOfDay: Int,
        daysOfWeek: Set<Int> = emptySet(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Boolean {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = epochMs }
        val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val isoDay = calendarDayToIso(cal.get(Calendar.DAY_OF_WEEK))
        val prevIsoDay = if (isoDay == 1) 7 else isoDay - 1

        val start = startMinutesOfDay.coerceIn(0, 1439)
        val end = endMinutesOfDay.coerceIn(0, 1439)

        if (start == end) {
            return daysOfWeek.isEmpty() || isoDay in daysOfWeek
        }

        return if (start < end) {
            val dayOk = daysOfWeek.isEmpty() || isoDay in daysOfWeek
            dayOk && minuteOfDay in start until end
        } else {
            // Overnight range (e.g. 23:00 -> 07:00)
            if (minuteOfDay >= start) {
                daysOfWeek.isEmpty() || isoDay in daysOfWeek
            } else if (minuteOfDay < end) {
                daysOfWeek.isEmpty() || prevIsoDay in daysOfWeek
            } else {
                false
            }
        }
    }

    /**
     * Next moment the result of [isInsideWindow] can change, or null for a window that never closes.
     */
    fun nextBoundaryMs(
        epochMs: Long,
        startMinutesOfDay: Int,
        endMinutesOfDay: Int,
        daysOfWeek: Set<Int> = emptySet(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Long? {
        val start = startMinutesOfDay.coerceIn(0, 1439)
        val end = endMinutesOfDay.coerceIn(0, 1439)
        val boundaries = when {
            start != end -> listOf(start, end)
            daysOfWeek.isEmpty() -> return null
            else -> listOf(0) // A whole-day window only changes at midnight.
        }
        return boundaries.minOf { nextOccurrenceMs(epochMs, it, timeZone) }
    }

    private fun nextOccurrenceMs(epochMs: Long, minuteOfDay: Int, timeZone: TimeZone): Long {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = epochMs
            set(Calendar.HOUR_OF_DAY, minuteOfDay / 60)
            set(Calendar.MINUTE, minuteOfDay % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= epochMs) cal.add(Calendar.DAY_OF_YEAR, 1)
        return cal.timeInMillis
    }

    fun formatMinutesOfDay(minutes: Int): String {
        val clamped = minutes.coerceIn(0, 1439)
        val h = clamped / 60
        val m = clamped % 60
        return "%02d:%02d".format(Locale.US, h, m)
    }

    private fun calendarDayToIso(calendarDay: Int): Int = when (calendarDay) {
        Calendar.MONDAY -> 1
        Calendar.TUESDAY -> 2
        Calendar.WEDNESDAY -> 3
        Calendar.THURSDAY -> 4
        Calendar.FRIDAY -> 5
        Calendar.SATURDAY -> 6
        Calendar.SUNDAY -> 7
        else -> 1
    }
}
