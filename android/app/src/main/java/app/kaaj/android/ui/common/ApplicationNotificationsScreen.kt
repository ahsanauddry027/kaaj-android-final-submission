package app.kaaj.android.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import androidx.paging.LoadState
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import app.kaaj.android.R
import app.kaaj.android.push.PushControls
import app.kaaj.android.data.CursorPagingSource
import app.kaaj.android.data.model.ApplicationUpdate
import app.kaaj.android.data.net.ApiException
import app.kaaj.android.domain.Format

@Composable
fun ApplicationNotificationsScreen(seekerId: String?, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val notifications = LocalAppContainer.current.notifications
    val pages = remember(notifications, seekerId) {
        Pager(PagingConfig(pageSize = 20, initialLoadSize = 20, enablePlaceholders = false)) {
            CursorPagingSource(notifications::page)
        }.flow
    }
    val updates = pages.collectAsLazyPagingItems()
    val refresh = updates.loadState.refresh
    val listState = rememberLazyListState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, notifications, listState) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val acknowledged = mutableSetOf<String>()
            snapshotFlow { listState.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String } }
                .conflate().collect { visible ->
                    val ids = visible.filterNot(acknowledged::contains)
                    if (ids.isNotEmpty()) {
                        while (true) {
                            try {
                                notifications.seen(ids)
                                acknowledged.addAll(ids)
                                break
                            } catch (_: ApiException) {
                                delay(5_000)
                            }
                        }
                    }
                }
        }
    }
    Scaffold(topBar = {
        KaajTopBar(stringResource(if (seekerId == null) R.string.notifications_title else R.string.application_updates), onBack) {
            TextButton(onClick = updates::refresh, enabled = refresh !is LoadState.Loading) {
                Text(stringResource(R.string.application_refresh))
            }
        }
    }) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (seekerId != null) item { PushControls(seekerId) }
            when {
                refresh is LoadState.Error -> item { ErrorState(refresh.error as ApiException, onRetry = updates::retry) }
                refresh is LoadState.Loading -> item { LoadingBox() }
                updates.itemCount == 0 -> item {
                    Text(stringResource(if (seekerId == null) R.string.notifications_no_applications else R.string.application_updates_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(updates.itemCount, key = updates.itemKey { it.id }) { index ->
                updates[index]?.let { update -> UpdateCard(update, onClick = { onOpen(update.applicationId) }) }
            }
            when (val append = updates.loadState.append) {
                is LoadState.Loading -> item { LoadingBox() }
                is LoadState.Error -> item { ErrorState(append.error as ApiException, onRetry = updates::retry) }
                else -> Unit
            }
        }
    }
}

@Composable
private fun UpdateCard(update: ApplicationUpdate, onClick: () -> Unit) {
    val bangla = isBangla()
    val title = if (bangla) update.titleBn.ifBlank { update.titleEn } else update.titleEn.ifBlank { update.titleBn }
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            update.employerName?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            update.applicantName?.let {
                Text(stringResource(R.string.notifications_applied, it), style = MaterialTheme.typography.bodyMedium)
            }
            ApplicationStatusPill(update.status)
            Text(Format.dateTime(update.at, bangla), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
