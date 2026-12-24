package io.github.mostafatarek00.alertflow.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.mostafatarek00.alertflow.R
import io.github.mostafatarek00.alertflow.domain.engine.ScheduleEvaluator

private enum class TimeField { START, END }

@Composable
fun TimeRangeField(startMinutes: Int, endMinutes: Int, onChange: (start: Int, end: Int) -> Unit) {
    var editing by remember { mutableStateOf<TimeField?>(null) }

    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TimeCard(stringResource(R.string.time_from), startMinutes, Modifier.weight(1f)) { editing = TimeField.START }
        TimeCard(stringResource(R.string.time_to), endMinutes, Modifier.weight(1f)) { editing = TimeField.END }
    }

    editing?.let { field ->
        TimeDialog(
            title = stringResource(if (field == TimeField.START) R.string.time_from else R.string.time_to),
            minutes = if (field == TimeField.START) startMinutes else endMinutes,
            onConfirm = { minutes ->
                if (field == TimeField.START) onChange(minutes, endMinutes) else onChange(startMinutes, minutes)
                editing = null
            },
            onDismiss = { editing = null },
        )
    }
}

@Composable
private fun TimeCard(label: String, minutes: Int, modifier: Modifier, onClick: () -> Unit) {
    OutlinedCard(onClick = onClick, modifier = modifier) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = ScheduleEvaluator.formatMinutesOfDay(minutes),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(title: String, minutes: Int, onConfirm: (Int) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(
        initialHour = minutes / 60,
        initialMinute = minutes % 60,
        is24Hour = true,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimeInput(state = state, modifier = Modifier.fillMaxWidth()) },
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour * 60 + state.minute) }) {
                Text(stringResource(R.string.action_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
