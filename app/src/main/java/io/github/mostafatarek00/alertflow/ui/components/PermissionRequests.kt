package io.github.mostafatarek00.alertflow.ui.components

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.github.mostafatarek00.alertflow.R
import io.github.mostafatarek00.alertflow.utils.PermissionUtils

/** Runtime permission requests, one method per feature that needs them. */
class PermissionRequests internal constructor(
    private val context: Context,
    /** Changes after every answer, so screens know to check permissions again. */
    val refreshTick: Int,
    private val launch: (permissions: List<String>, deniedMessage: Int) -> Unit,
) {
    fun requestCore() = launch(PermissionUtils.requiredCorePermissions().toList(), R.string.permission_core_denied)

    fun requestBluetooth() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            launch(listOf(Manifest.permission.BLUETOOTH_CONNECT), R.string.setup_bt_optional_denied)
        }
    }

    /** Android only accepts the background request after location is allowed, so this takes two steps. */
    fun requestWifiName() {
        if (!PermissionUtils.hasFineLocation(context)) {
            launch(
                listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                R.string.setup_location_optional_denied,
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            launch(listOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION), R.string.wifi_name_needs_background)
        }
    }
}

/**
 * @param onDenied receives a message when something was refused. Android stops showing the question
 * after repeated refusals, so the message should come with a way to open the app settings.
 */
@Composable
fun rememberPermissionRequests(onChanged: () -> Unit, onDenied: (String) -> Unit): PermissionRequests {
    val context = LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }
    var deniedMessage by rememberSaveable { mutableStateOf<Int?>(null) }
    val currentOnChanged by rememberUpdatedState(onChanged)
    val currentOnDenied by rememberUpdatedState(onDenied)

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        refreshTick += 1
        currentOnChanged()
        // An empty result means the question was interrupted, not answered.
        if (results.any { !it.value }) deniedMessage?.let { currentOnDenied(context.getString(it)) }
    }

    return remember(context, refreshTick) {
        PermissionRequests(context, refreshTick) { permissions, message ->
            deniedMessage = message
            launcher.launch(permissions.toTypedArray())
        }
    }
}
