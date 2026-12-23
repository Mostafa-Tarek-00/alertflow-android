package io.github.mostafatarek00.alertflow.ui.setup

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.mostafatarek00.alertflow.BuildConfig
import io.github.mostafatarek00.alertflow.R
import io.github.mostafatarek00.alertflow.helpers.SystemSettingsHelper
import io.github.mostafatarek00.alertflow.ui.components.rememberResumeTick
import io.github.mostafatarek00.alertflow.utils.PermissionUtils

@Composable
fun SetupScreen(
    hasPhonePermission: Boolean,
    hasNotificationPermission: Boolean,
    onRequestCorePermissions: () -> Unit,
    onRequestBluetoothPermission: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val resumeTick = rememberResumeTick()

    val ignoringBatteryOpt = remember(resumeTick) {
        PermissionUtils.isIgnoringBatteryOptimizations(context)
    }
    val canUseFullScreenIntent = remember(resumeTick) {
        PermissionUtils.canUseFullScreenIntent(context)
    }
    val hasNotifAccess = remember(resumeTick) {
        PermissionUtils.hasNotificationListenerAccess(context)
    }
    val hasBluetoothPerm = remember(resumeTick) {
        PermissionUtils.hasBluetoothConnect(context)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                text = stringResource(R.string.setup_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.setup_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        item {
            ChecklistCard(
                title = stringResource(R.string.setup_core_perms_title),
                description = stringResource(R.string.setup_core_perms_desc),
                isDone = hasPhonePermission && hasNotificationPermission,
                actionLabel = stringResource(R.string.setup_grant_permissions),
                onAction = onRequestCorePermissions,
            )
        }

        item {
            ChecklistCard(
                title = stringResource(R.string.setup_battery_opt_title),
                description = stringResource(R.string.setup_battery_opt_desc),
                isDone = ignoringBatteryOpt,
                actionLabel = stringResource(R.string.setup_disable_battery_opt),
                onAction = { SystemSettingsHelper.openBatteryOptimizationExemption(context) },
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            item {
                ChecklistCard(
                    title = stringResource(R.string.setup_fullscreen_title),
                    description = stringResource(R.string.setup_fullscreen_desc),
                    isDone = canUseFullScreenIntent,
                    actionLabel = stringResource(R.string.setup_open_fullscreen_settings),
                    onAction = { SystemSettingsHelper.openFullScreenIntentSettings(context) },
                )
            }
        }

        item {
            ChecklistCard(
                title = stringResource(R.string.setup_notif_access_title),
                description = stringResource(R.string.setup_notif_access_desc),
                isDone = hasNotifAccess,
                actionLabel = stringResource(R.string.editor_open_notif_access),
                onAction = { SystemSettingsHelper.openNotificationListenerSettings(context) },
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            item {
                ChecklistCard(
                    title = stringResource(R.string.setup_bt_perm_title),
                    description = stringResource(R.string.setup_bt_perm_desc),
                    isDone = hasBluetoothPerm,
                    actionLabel = stringResource(R.string.editor_grant_bt_permission),
                    onAction = onRequestBluetoothPermission,
                )
            }
        }

        item {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.setup_oem_survival_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.setup_oem_survival_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(onClick = { SystemSettingsHelper.openAppDetails(context) }) {
                        Text(stringResource(R.string.setup_open_app_info))
                    }
                }
            }
        }

        item {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.setup_gsconnect_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.setup_gsconnect_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = BuildConfig.APPLICATION_ID,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    OutlinedButton(
                        onClick = {
                            SystemSettingsHelper.copyToClipboard(
                                context = context,
                                label = "AlertFlow Package ID",
                                text = BuildConfig.APPLICATION_ID,
                            )
                            onShowMessage(context.getString(R.string.setup_package_copied))
                        },
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.setup_copy_package_id))
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun ChecklistCard(
    title: String,
    description: String,
    isDone: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isDone) Icons.Default.CheckCircle else Icons.Default.Warning,
                    contentDescription = null,
                    tint = if (isDone) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!isDone) {
                Button(onClick = onAction) {
                    Text(actionLabel)
                }
            }
        }
    }
}
