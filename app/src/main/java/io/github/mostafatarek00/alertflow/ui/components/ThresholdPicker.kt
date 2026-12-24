package io.github.mostafatarek00.alertflow.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.mostafatarek00.alertflow.R
import kotlin.math.roundToInt

/**
 * Picks an exact value such as 19% or 75%: drag for a rough value, tap minus or plus for single
 * steps, type a number, or tap a common value.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThresholdPicker(
    value: Int,
    range: IntRange,
    unit: String,
    commonValues: List<Int>,
    onChange: (Int) -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalIconButton(onClick = { onChange(value - 1) }, enabled = value > range.first) {
                Icon(Icons.Default.Remove, contentDescription = stringResource(R.string.action_decrease))
            }
            // Numbers and their unit read left to right in Arabic as well.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                NumericInputField(
                    value = value,
                    min = range.first,
                    max = range.last,
                    onValueChange = onChange,
                    suffix = unit,
                    textStyle = MaterialTheme.typography.headlineMedium.copy(textAlign = TextAlign.Center),
                    modifier = Modifier.width(148.dp),
                )
            }
            FilledTonalIconButton(onClick = { onChange(value + 1) }, enabled = value < range.last) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.action_increase))
            }
        }
        Slider(
            value = value.coerceIn(range).toFloat(),
            onValueChange = { onChange(it.roundToInt().coerceIn(range)) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            commonValues.forEach { common ->
                FilterChip(
                    selected = value == common,
                    onClick = { onChange(common) },
                    label = { Text("$common$unit") },
                )
            }
        }
    }
}
