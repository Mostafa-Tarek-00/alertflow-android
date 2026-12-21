package io.github.mostafatarek00.alertflow.ui.alert

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.mostafatarek00.alertflow.AlertFlowApp
import io.github.mostafatarek00.alertflow.R
import io.github.mostafatarek00.alertflow.ui.theme.AlertFlowTheme
import io.github.mostafatarek00.alertflow.utils.TimeFormatUtils
import kotlinx.coroutines.delay

/**
 * Per-rule opt-in lock-screen alert overlay card.
 * Displays directly over the lock screen without requiring PIN/biometrics so the user
 * can silence any looping alarm and clear the notification with a single tap.
 */
class LockScreenAlertActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableLockScreenDisplay()
        renderFromIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        renderFromIntent(intent)
    }

    private fun enableLockScreenDisplay() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun renderFromIntent(intent: Intent) {
        val app = application as AlertFlowApp
        val ruleId = intent.getStringExtra(EXTRA_RULE_ID).orEmpty()
        val ruleName = intent.getStringExtra(EXTRA_RULE_NAME).orEmpty()
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val body = intent.getStringExtra(EXTRA_BODY).orEmpty()
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1).takeIf { it >= 0 }

        setContent {
            AlertFlowTheme {
                val activeAlerts by app.coordinator.activeAlerts.collectAsState()
                val activeInfo = activeAlerts[ruleId]
                val stillActive = ruleId.isEmpty() || activeInfo != null

                LaunchedEffect(stillActive) {
                    if (!stillActive) finish()
                }

                val stopAndClose = {
                    if (ruleId.isNotEmpty()) {
                        app.coordinator.stopAlertByUser(ruleId, notificationId)
                    } else {
                        app.coordinator.stopAllActiveAlerts()
                    }
                    finish()
                }

                // Back button also cleanly stops & closes instead of hiding an active alarm blindly.
                BackHandler(onBack = stopAndClose)

                LockScreenAlertCard(
                    ruleName = ruleName,
                    title = title,
                    body = body,
                    startedAtMs = activeInfo?.triggeredAtMs ?: System.currentTimeMillis(),
                    onStop = stopAndClose,
                )
            }
        }
    }

    companion object {
        private const val EXTRA_RULE_ID = "extra_rule_id"
        private const val EXTRA_RULE_NAME = "extra_rule_name"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_BODY = "extra_body"
        private const val EXTRA_NOTIFICATION_ID = "extra_notification_id"

        fun createIntent(
            context: Context,
            ruleId: String,
            ruleName: String,
            title: String,
            body: String,
            notificationId: Int,
        ): Intent = Intent(context, LockScreenAlertActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_RULE_ID, ruleId)
            putExtra(EXTRA_RULE_NAME, ruleName)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_BODY, body)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
    }
}

@Composable
private fun LockScreenAlertCard(
    ruleName: String,
    title: String,
    body: String,
    startedAtMs: Long,
    onStop: () -> Unit,
) {
    var elapsedSec by remember(startedAtMs) {
        mutableLongStateOf(((System.currentTimeMillis() - startedAtMs) / 1000L).coerceAtLeast(0L))
    }
    LaunchedEffect(startedAtMs) {
        while (true) {
            delay(1_000L)
            elapsedSec = ((System.currentTimeMillis() - startedAtMs) / 1000L).coerceAtLeast(0L)
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp, vertical = 48.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Text(
                        text = "${stringResource(R.string.app_name)} • ${TimeFormatUtils.formatDurationMmSs(elapsedSec)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }

                Spacer(modifier = Modifier.height(32.dp))

                Icon(
                    imageVector = Icons.Default.NotificationsActive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(72.dp),
                )

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = title.ifBlank { ruleName },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )

                if (body.isNotBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Button(
                onClick = onStop,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.StopCircle,
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                )
                Spacer(modifier = Modifier.size(12.dp))
                Text(
                    text = stringResource(R.string.lock_screen_stop_close),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
