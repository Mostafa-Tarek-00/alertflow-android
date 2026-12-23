package io.github.mostafatarek00.alertflow.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

/**
 * Compact 4-bar visual signal strength meter for the Live Diagnostics Dashboard.
 */
@Composable
fun SignalBarsIndicator(
    level: Int,
    modifier: Modifier = Modifier,
) {
    val activeColor = when {
        level >= 3 -> MaterialTheme.colorScheme.secondary
        level == 2 -> MaterialTheme.colorScheme.primary
        level == 1 -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val inactiveColor = MaterialTheme.colorScheme.surfaceVariant

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        for (bar in 1..4) {
            val filled = level >= bar
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .height((5 + bar * 4).dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (filled) activeColor else inactiveColor),
            )
        }
    }
}
