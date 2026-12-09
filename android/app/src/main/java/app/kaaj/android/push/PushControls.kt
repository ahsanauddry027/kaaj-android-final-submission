package app.kaaj.android.push

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.kaaj.android.R
import app.kaaj.android.ui.common.LocalAppContainer
import kotlinx.coroutines.launch

@Composable
fun PushControls(owner: String) {
    val push = LocalAppContainer.current.push
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var enabled by remember(owner) { mutableStateOf(push.enabledFor(owner)) }
    var allowed by remember { mutableStateOf(push.allowed()) }
    var denied by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    LifecycleResumeEffect(owner) {
        allowed = push.allowed()
        enabled = push.enabledFor(owner)
        onPauseOrDispose { }
    }
    fun enable() {
        busy = true
        scope.launch {
            try {
                enabled = push.enable(owner)
                error = !enabled
            } finally { busy = false }
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { accepted ->
        allowed = push.allowed()
        denied = !accepted || !allowed
        if (accepted && allowed) enable()
    }
    fun openSettings() {
        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }
    val needsSettings = !allowed && (denied || Build.VERSION.SDK_INT < 33)
    Column {
        OutlinedButton(enabled = !busy, onClick = {
            error = false
            when {
                !push.configured -> error = true
                enabled -> {
                    busy = true
                    scope.launch {
                        try {
                            push.disable()
                            enabled = false
                        } finally { busy = false }
                    }
                }
                needsSettings -> openSettings()
                !allowed && Build.VERSION.SDK_INT >= 33 -> permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else -> enable()
            }
        }) {
            val label = when {
                enabled -> R.string.push_disable
                needsSettings -> R.string.push_settings
                else -> R.string.push_enable
            }
            Text(stringResource(label))
        }
        if (enabled && !allowed) {
            TextButton(onClick = ::openSettings) { Text(stringResource(R.string.push_settings)) }
        }
        if (error) Text(stringResource(if (push.configured) R.string.push_failed else R.string.push_no_config))
    }
}
