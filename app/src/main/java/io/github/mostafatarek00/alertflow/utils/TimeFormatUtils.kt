package io.github.mostafatarek00.alertflow.utils

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TimeFormatUtils {

    fun formatDurationMmSs(elapsedSec: Long): String {
        val safeSec = elapsedSec.coerceAtLeast(0L)
        val minutes = safeSec / 60L
        val seconds = safeSec % 60L
        return String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }

    fun formatEventTimestamp(epochMs: Long): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        return formatter.format(Date(epochMs))
    }
}
