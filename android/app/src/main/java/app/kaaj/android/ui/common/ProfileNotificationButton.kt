package app.kaaj.android.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.kaaj.android.R
import app.kaaj.android.data.net.ApiException
import kotlinx.coroutines.delay

@Composable
fun ProfileNotificationButton(onClick: () -> Unit) {
    val notifications = LocalAppContainer.current.notifications
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var unread by remember(notifications) { mutableStateOf(false) }
    LaunchedEffect(lifecycle, notifications) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                try {
                    unread = notifications.hasUnread()
                } catch (_: ApiException) {
                    // Keep the last known badge when the USB connection is temporarily unavailable.
                }
                delay(10_000)
            }
        }
    }
    IconButton(onClick = onClick) {
        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_notification_bell),
                stringResource(if (unread) R.string.notifications_unread else R.string.notifications_title))
            if (unread) {
                Icon(Icons.Filled.Star, contentDescription = null,
                    modifier = Modifier.align(Alignment.TopEnd).size(15.dp)
                        .background(MaterialTheme.colorScheme.surface, CircleShape),
                    tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}
