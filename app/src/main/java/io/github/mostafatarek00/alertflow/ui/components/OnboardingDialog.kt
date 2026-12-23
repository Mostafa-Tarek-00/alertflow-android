package io.github.mostafatarek00.alertflow.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.mostafatarek00.alertflow.R
import io.github.mostafatarek00.alertflow.domain.plugin.BuiltinTemplates
import io.github.mostafatarek00.alertflow.domain.plugin.RuleTemplate
import io.github.mostafatarek00.alertflow.helpers.SystemSettingsHelper
import io.github.mostafatarek00.alertflow.utils.PermissionUtils

/**
 * Clean 3-step first-run onboarding wizard guiding new users through permissions,
 * battery optimization exemption, and optional starter templates.
 */
@Composable
fun OnboardingDialog(
    hasCorePermissions: Boolean,
    onRequestCorePermissions: () -> Unit,
    onAddStarterTemplate: (RuleTemplate) -> Unit,
    onComplete: () -> Unit,
) {
    val context = LocalContext.current
    val resumeTick = rememberResumeTick()
    val batteryExempt = remember(resumeTick) { PermissionUtils.isIgnoringBatteryOptimizations(context) }
    var step by remember { mutableIntStateOf(0) }

    AlertDialog(
        onDismissRequest = onComplete,
        icon = {
            Icon(
                imageVector = Icons.Default.NotificationsActive,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = {
            Text(
                text = when (step) {
                    0 -> stringResource(R.string.onboard_step1_title)
                    1 -> stringResource(R.string.onboard_step2_title)
                    else -> stringResource(R.string.onboard_step3_title)
                },
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.onboard_progress, step + 1, 3),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                when (step) {
                    0 -> {
                        Text(
                            text = stringResource(R.string.onboard_step1_body),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (hasCorePermissions) {
                            DoneBadge(stringResource(R.string.onboard_done))
                        } else {
                            Button(
                                onClick = onRequestCorePermissions,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.setup_grant_permissions))
                            }
                        }
                    }
                    1 -> {
                        Text(
                            text = stringResource(R.string.onboard_step2_body),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (batteryExempt) {
                            DoneBadge(stringResource(R.string.onboard_done))
                        } else {
                            Button(
                                onClick = { SystemSettingsHelper.openBatteryOptimizationExemption(context) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.setup_disable_battery_opt))
                            }
                        }
                    }
                    else -> {
                        Text(
                            text = stringResource(R.string.onboard_step3_body),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Button(
                            onClick = {
                                onAddStarterTemplate(BuiltinTemplates.sim1SignalPairTemplate())
                                onComplete()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.onboard_add_sim1_pair))
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        OutlinedButton(
                            onClick = {
                                onAddStarterTemplate(BuiltinTemplates.batteryLowTemplate())
                                onComplete()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.onboard_add_battery_low))
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (step < 2) {
                TextButton(onClick = { step += 1 }) {
                    Text(stringResource(R.string.action_next))
                }
            } else {
                TextButton(onClick = onComplete) {
                    Text(stringResource(R.string.action_finish))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onComplete) {
                Text(stringResource(R.string.action_skip))
            }
        },
    )
}

@Composable
private fun DoneBadge(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.secondary,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
