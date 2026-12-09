package app.kaaj.android.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import app.kaaj.android.R
import app.kaaj.android.data.CursorPagingSource
import app.kaaj.android.data.model.ChatMessage
import app.kaaj.android.data.model.Me
import app.kaaj.android.data.net.ApiException
import app.kaaj.android.domain.Format
import app.kaaj.android.ui.common.ErrorState
import app.kaaj.android.ui.common.KaajTopBar
import app.kaaj.android.ui.common.LoadingBox
import app.kaaj.android.ui.common.LocalAppContainer
import app.kaaj.android.ui.common.errorText
import app.kaaj.android.ui.common.isBangla
import java.util.UUID
import kotlinx.coroutines.launch

@Composable
fun ChatScreen(applicationId: String, contact: String, me: Me, onBack: () -> Unit) {
    val chat = LocalAppContainer.current.chat
    val history = remember(applicationId, chat) {
        Pager(PagingConfig(pageSize = 30, initialLoadSize = 30, enablePlaceholders = false)) {
            CursorPagingSource { cursor, size -> chat.messages(applicationId, cursor, size) }
        }.flow
    }.collectAsLazyPagingItems()
    val refresh = history.loadState.refresh
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    var draft by rememberSaveable(applicationId) { mutableStateOf("") }
    var pendingKey by rememberSaveable(applicationId) { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    var sendError by remember { mutableStateOf<ApiException?>(null) }
    Scaffold(topBar = {
        KaajTopBar(title = contact.ifBlank { stringResource(R.string.chat_title) }, onBack = onBack) {
            TextButton(onClick = history::refresh, enabled = refresh !is LoadState.Loading) {
                Text(stringResource(R.string.application_refresh))
            }
        }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                when {
                    refresh is LoadState.Error -> ErrorState(refresh.error as ApiException, onRetry = history::retry)
                    refresh is LoadState.Loading && history.itemCount == 0 -> LoadingBox()
                    history.itemCount == 0 -> Text(stringResource(R.string.chat_empty))
                    else -> LazyColumn(
                        state = list, reverseLayout = true, modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(history.itemCount, key = history.itemKey { it.id }) { index ->
                            history[index]?.let { Bubble(it, it.senderId == me.id, contact) }
                        }
                        when (val older = history.loadState.append) {
                            is LoadState.Error -> item { ErrorState(older.error as ApiException, onRetry = history::retry) }
                            LoadState.Loading -> item { LoadingBox() }
                            else -> Unit
                        }
                    }
                }
            }
            sendError?.let { Text(errorText(it), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 12.dp)) }
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = draft, onValueChange = {
                    if (it.length <= 2000 && it != draft) {
                        draft = it
                        pendingKey = null
                        sendError = null
                    }
                }, enabled = !sending, maxLines = 4, label = { Text(stringResource(R.string.chat_message)) },
                    modifier = Modifier.weight(1f))
                Button(enabled = !sending && draft.isNotBlank() && refresh is LoadState.NotLoading, onClick = {
                    if (sending) return@Button
                    sending = true
                    val key = pendingKey ?: UUID.randomUUID().toString()
                    pendingKey = key
                    scope.launch {
                        try {
                            chat.send(applicationId, key, draft.trim())
                            pendingKey = null
                            draft = ""
                            sendError = null
                            history.refresh()
                            list.requestScrollToItem(0)
                        } catch (error: ApiException) {
                            sendError = error
                        } finally {
                            sending = false
                        }
                    }
                }) { Text(stringResource(R.string.chat_send)) }
            }
        }
    }
}

@Composable
private fun Bubble(message: ChatMessage, mine: Boolean, contact: String) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
        Surface(color = if (mine) colors.primaryContainer else colors.surfaceVariant,
            shape = RoundedCornerShape(12.dp), modifier = Modifier.widthIn(max = 300.dp)) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                val author = if (mine) stringResource(R.string.chat_you) else contact.ifBlank { stringResource(R.string.chat_other) }
                Text(author, style = MaterialTheme.typography.labelMedium)
                Text(message.text, style = MaterialTheme.typography.bodyLarge)
                Text(Format.dateTime(message.sentAt, isBangla()), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
