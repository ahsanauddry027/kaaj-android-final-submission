package app.kaaj.android.ui.seeker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.kaaj.android.R
import app.kaaj.android.data.SeekerRepository
import app.kaaj.android.data.model.JobHit
import app.kaaj.android.data.model.JobsForYouPage
import app.kaaj.android.data.net.ApiException
import app.kaaj.android.domain.Format
import app.kaaj.android.ui.common.ErrorState
import app.kaaj.android.ui.common.KaajTopBar
import app.kaaj.android.ui.common.KaajViewModel
import app.kaaj.android.ui.common.LoadingBox
import app.kaaj.android.ui.common.LocalAppContainer
import app.kaaj.android.ui.common.MessageEffect
import app.kaaj.android.ui.common.isBangla
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class JobsForYouViewModel(private val seeker: SeekerRepository) : KaajViewModel() {
    var page by mutableStateOf<JobsForYouPage?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<ApiException?>(null)
        private set
    private var request: Job? = null
    private val changingSaved = mutableSetOf<String>()
    // A refresh must see the saved state written by any preceding star tap.
    private val updates = Mutex()

    fun refresh() {
        request?.cancel()
        page = null
        load(null)
    }

    fun more() {
        if (!loading) page?.nextCursor?.let(::load)
    }

    private fun load(cursor: String?) {
        loading = true
        error = null
        request = viewModelScope.launch {
            try {
                updates.withLock {
                    val next = seeker.jobsForYou(cursor)
                    page = if (cursor == null || next.needsOccupations) next else {
                        val items = (page?.items.orEmpty() + next.items).distinctBy { it.job.id }
                        next.copy(items = items)
                    }
                }
            } catch (e: ApiException) {
                error = e
            } finally {
                if (isActive) loading = false
            }
        }
    }

    fun toggleSaved(hit: JobHit) {
        if (!changingSaved.add(hit.job.id)) return
        viewModelScope.launch {
            try {
                updates.withLock {
                    val saved = !hit.saved
                    seeker.setSaved(hit.job.id, saved)
                    page = page?.let { current ->
                        current.copy(items = current.items.map { if (it.job.id == hit.job.id) it.copy(saved = saved) else it })
                    }
                    say(if (saved) R.string.job_saved_done else R.string.job_unsaved_done)
                }
            } catch (e: ApiException) {
                say(e)
            } finally {
                changingSaved.remove(hit.job.id)
            }
        }
    }
}

@Composable
fun JobsForYouScreen(snackbar: SnackbarHostState, onBack: () -> Unit, onOpenJob: (String) -> Unit, onOpenProfile: () -> Unit) {
    val container = LocalAppContainer.current
    val vm: JobsForYouViewModel = viewModel { JobsForYouViewModel(container.seeker) }
    MessageEffect(vm.messages, snackbar)
    LaunchedEffect(vm) { vm.refresh() }

    Scaffold(topBar = {
        KaajTopBar(stringResource(R.string.jobs_for_you), onBack) {
            TextButton(onClick = vm::refresh, enabled = !vm.loading) { Text(stringResource(R.string.application_refresh)) }
        }
    }) { padding ->
        val page = vm.page
        val error = vm.error
        val bangla = isBangla()
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            if (page != null && page.items.isEmpty()) {
                item {
                    Text(stringResource(if (page.needsOccupations) R.string.jobs_for_you_setup else R.string.jobs_for_you_empty))
                }
                item { Button(onClick = onOpenProfile) { Text(stringResource(R.string.jobs_for_you_edit)) } }
            }
            items(page?.items.orEmpty(), key = { it.job.id }) { hit ->
                SeekerJobCard(hit, onClick = { onOpenJob(hit.job.id) }, onToggleSave = { vm.toggleSaved(hit) },
                    reason = stringResource(R.string.jobs_for_you_reason, Format.termName(hit.job.occupation, bangla)))
            }
            when {
                vm.loading -> item { LoadingBox() }
                error != null -> item { ErrorState(error, onRetry = if (page == null) vm::refresh else vm::more) }
                page?.nextCursor != null -> item {
                    OutlinedButton(onClick = vm::more) { Text(stringResource(R.string.common_load_more)) }
                }
            }
        }
    }
}
