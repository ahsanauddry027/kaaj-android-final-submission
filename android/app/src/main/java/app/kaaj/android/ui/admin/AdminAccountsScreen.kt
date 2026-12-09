package app.kaaj.android.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.LoadState
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import app.kaaj.android.R
import app.kaaj.android.data.AdminRepository
import app.kaaj.android.data.CursorPagingSource
import app.kaaj.android.data.model.AdminAccount
import app.kaaj.android.data.model.Role
import app.kaaj.android.data.net.ApiException
import app.kaaj.android.ui.common.ErrorState
import app.kaaj.android.ui.common.KaajTopBar
import app.kaaj.android.ui.common.KaajViewModel
import app.kaaj.android.ui.common.LoadingBox
import app.kaaj.android.ui.common.LocalAppContainer
import app.kaaj.android.ui.common.MessageEffect
import app.kaaj.android.ui.common.errorText
import app.kaaj.android.ui.common.label
import kotlinx.coroutines.launch

internal class AccountDeletionViewModel(private val admin: AdminRepository) : KaajViewModel() {
    var target by mutableStateOf<AdminAccount?>(null)
        private set
    var reason by mutableStateOf("")
    var submitting by mutableStateOf(false)
        private set
    var error by mutableStateOf<ApiException?>(null)
        private set
    var refreshNeeded by mutableStateOf(false)

    fun select(account: AdminAccount?) {
        if (submitting) return
        target = account
        reason = ""
        error = null
    }

    fun confirm() {
        val account = target ?: return
        val note = reason.trim()
        if (submitting || note.isBlank() || note.length > 500) return
        submitting = true
        error = null
        viewModelScope.launch {
            try {
                admin.deleteAccount(account.id, note)
                target = null
                refreshNeeded = true
                say(R.string.admin_account_deleted)
            } catch (failure: ApiException) {
                if (failure.status == 404) {
                    target = null
                    refreshNeeded = true
                    say(failure)
                } else {
                    error = failure
                }
            } finally {
                submitting = false
            }
        }
    }
}

@Composable
fun AdminAccountsScreen(snackbar: SnackbarHostState, onBack: () -> Unit) {
    val admin = LocalAppContainer.current.admin
    val vm: AccountDeletionViewModel = viewModel { AccountDeletionViewModel(admin) }
    var query by rememberSaveable { mutableStateOf("") }
    val search = query.trim()
    val pages = remember(admin, search) {
        Pager(PagingConfig(pageSize = 20, initialLoadSize = 20, enablePlaceholders = false)) {
            CursorPagingSource { cursor, size -> admin.accounts(search, cursor, size) }
        }.flow
    }
    val accounts = pages.collectAsLazyPagingItems()
    MessageEffect(vm.messages, snackbar)
    LaunchedEffect(vm.refreshNeeded) {
        if (vm.refreshNeeded) {
            accounts.refresh()
            vm.refreshNeeded = false
        }
    }

    Scaffold(topBar = { KaajTopBar(stringResource(R.string.admin_accounts), onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true,
                label = { Text(stringResource(R.string.admin_account_search)) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (val state = accounts.loadState.refresh) {
                    is LoadState.Loading -> item { LoadingBox() }
                    is LoadState.Error -> item { ErrorState(state.error as ApiException, onRetry = accounts::retry) }
                    else -> if (accounts.itemCount == 0) item { Text(stringResource(R.string.admin_accounts_empty)) }
                }
                items(accounts.itemCount, key = accounts.itemKey { it.id }) { index ->
                    accounts[index]?.let { account ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp)) {
                                account.name?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
                                Text(account.email)
                                Text(account.role.label(), style = MaterialTheme.typography.bodySmall)
                                TextButton(onClick = { vm.select(account) }) {
                                    Text(stringResource(R.string.admin_account_delete), color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
                when (val append = accounts.loadState.append) {
                    is LoadState.Loading -> item { LoadingBox() }
                    is LoadState.Error -> item { ErrorState(append.error as ApiException, onRetry = accounts::retry) }
                    else -> Unit
                }
            }
        }
    }
    vm.target?.let { account ->
        AlertDialog(
            onDismissRequest = { vm.select(null) },
            title = { Text(stringResource(R.string.admin_account_confirm, account.email)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(if (account.role == Role.EMPLOYER) R.string.admin_employer_delete_effect
                        else R.string.admin_seeker_delete_effect))
                    OutlinedTextField(value = vm.reason, onValueChange = { vm.reason = it },
                        label = { Text(stringResource(R.string.admin_account_reason)) }, maxLines = 4,
                        enabled = !vm.submitting, isError = vm.reason.length > 500)
                    vm.error?.let { Text(errorText(it), color = MaterialTheme.colorScheme.error) }
                }
            },
            dismissButton = {
                TextButton(onClick = { vm.select(null) }, enabled = !vm.submitting) { Text(stringResource(R.string.common_cancel)) }
            },
            confirmButton = {
                TextButton(onClick = vm::confirm, enabled = !vm.submitting && vm.reason.isNotBlank() && vm.reason.length <= 500) {
                    Text(stringResource(R.string.admin_account_delete))
                }
            },
        )
    }
}
