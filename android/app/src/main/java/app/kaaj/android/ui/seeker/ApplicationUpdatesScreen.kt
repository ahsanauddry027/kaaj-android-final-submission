package app.kaaj.android.ui.seeker

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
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
import app.kaaj.android.ui.common.ApplicationStatusPill
import app.kaaj.android.ui.common.ErrorState
import app.kaaj.android.ui.common.KaajTopBar
import app.kaaj.android.ui.common.LoadingBox
import app.kaaj.android.ui.common.LocalAppContainer
import app.kaaj.android.ui.common.isBangla

@Composable
fun ApplicationUpdatesScreen(owner: String, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val seeker = LocalAppContainer.current.seeker
    val pages = remember(seeker) {
        Pager(PagingConfig(pageSize = 20, initialLoadSize = 20, enablePlaceholders = false)) {
            CursorPagingSource(seeker::applicationUpdates)
        }.flow
    }
    val updates = pages.collectAsLazyPagingItems()
    val refresh = updates.loadState.refresh
    Scaffold(topBar = {
        KaajTopBar(stringResource(R.string.application_updates), onBack) {
            TextButton(onClick = updates::refresh, enabled = refresh !is LoadState.Loading) {
                Text(stringResource(R.string.application_refresh))
            }
        }
    }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { PushControls(owner) }
            when {
                refresh is LoadState.Error -> item { ErrorState(refresh.error as ApiException, onRetry = updates::retry) }
                refresh is LoadState.Loading -> item { LoadingBox() }
                updates.itemCount == 0 -> item {
                    Text(stringResource(R.string.application_updates_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            ApplicationStatusPill(update.status)
            Text(Format.dateTime(update.at, bangla), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
