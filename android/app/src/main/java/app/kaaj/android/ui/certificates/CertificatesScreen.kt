package app.kaaj.android.ui.certificates

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.kaaj.android.R
import app.kaaj.android.data.CertificateRepository
import app.kaaj.android.data.PickedFile
import app.kaaj.android.data.TaxonomyRepository
import app.kaaj.android.data.model.*
import app.kaaj.android.data.net.ApiException
import app.kaaj.android.domain.Format
import app.kaaj.android.ui.common.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

internal class CertificatesViewModel(
    private val repository: CertificateRepository,
    taxonomy: TaxonomyRepository,
    private val reviewer: Boolean,
) : KaajViewModel() {
    val skills = TermSearch(viewModelScope, taxonomy::skills)
    var selected by mutableStateOf<Term?>(null)
        private set
    var photo by mutableStateOf<PickedFile?>(null)
        private set
    var entries by mutableStateOf(emptyList<SkillCertificate>())
        private set
    var busy by mutableStateOf(false)
        private set
    var loadError by mutableStateOf<ApiException?>(null)
        private set
    private var key = UUID.randomUUID().toString()

    fun select(skill: Term?) {
        selected = skill
        key = UUID.randomUUID().toString()
    }

    fun attach(file: PickedFile) {
        photo = file
        key = UUID.randomUUID().toString()
    }

    fun refresh() {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                entries = if (reviewer) repository.pending() else repository.mine()
                loadError = null
            } catch (e: ApiException) {
                loadError = e
            } finally { busy = false }
        }
    }

    fun submit() {
        val skill = selected ?: return
        val image = photo ?: return
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                val result = repository.submit(skill.id, image, key)
                entries = listOf(result) + entries.filter { it.id != result.id }
                select(null)
                photo = null
                say(R.string.cert_sent)
            } catch (e: ApiException) {
                say(e)
            } finally { busy = false }
        }
    }

    fun review(id: String, decision: Decision, reason: String) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                repository.decide(id, decision, reason.trim().ifEmpty { null })
                entries = entries.filter { it.id != id }
                say(R.string.cert_reviewed)
            } catch (e: ApiException) {
                say(e)
            } finally { busy = false }
        }
    }
}

@Composable
fun CertificatesScreen(reviewer: Boolean, snackbar: SnackbarHostState, onBack: () -> Unit) {
    val container = LocalAppContainer.current
    val vm: CertificatesViewModel = viewModel { CertificatesViewModel(container.certificates, container.taxonomy, reviewer) }
    val scope = rememberCoroutineScope()
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    MessageEffect(vm.messages, snackbar)
    LaunchedEffect(Unit) { vm.refresh() }
    Scaffold(topBar = {
        KaajTopBar(stringResource(if (reviewer) R.string.cert_review else R.string.cert_title), onBack) {
            TextButton(onClick = vm::refresh, enabled = !vm.busy) { Text(stringResource(R.string.application_refresh)) }
        }
    }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).imePadding(), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!reviewer) item {
                SectionCard(title = stringResource(R.string.cert_add)) {
                    if (!vm.busy) {
                        SingleTermPicker(vm.skills, vm.selected, stringResource(R.string.cert_skill),
                            stringResource(R.string.job_skills_placeholder), vm::select)
                    }
                    DocumentPicker(!vm.busy, vm::attach, { scope.launch { snackbar.showSnackbar(it) } }, imagesOnly = true)
                    vm.photo?.let { Text(stringResource(R.string.cert_attached, it.name)) }
                    Button(onClick = vm::submit, enabled = vm.selected != null && vm.photo != null && !vm.busy) {
                        Text(stringResource(R.string.cert_submit))
                    }
                }
            }
            if (vm.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (vm.loadError != null) item { ErrorState(vm.loadError!!, vm::refresh) }
            else if (vm.entries.isEmpty() && !vm.busy) item {
                Text(stringResource(if (reviewer) R.string.cert_queue_empty else R.string.cert_empty))
            }
            items(vm.entries, key = { it.id }) { certificate ->
                SectionCard(title = Format.termName(certificate.skill, isBangla())) {
                    if (reviewer) Text(certificate.seekerName)
                    val status = when (certificate.status) {
                        CertificateStatus.PENDING -> R.string.cert_pending
                        CertificateStatus.APPROVED -> R.string.cert_approved
                        CertificateStatus.REJECTED -> R.string.cert_rejected
                    }
                    Text(stringResource(status), style = MaterialTheme.typography.labelLarge)
                    Text(Format.dateTime(certificate.reviewedAt ?: certificate.submittedAt, isBangla()))
                    certificate.reason?.let { Text(it) }
                    if (reviewer && certificate.fileKey != null) {
                        if (expanded == certificate.id) {
                            ReviewPhoto(certificate, vm.busy, vm::review)
                        } else {
                            OutlinedButton(onClick = { expanded = certificate.id }) { Text(stringResource(R.string.cert_inspect)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewPhoto(certificate: SkillCertificate, busy: Boolean, decide: (String, Decision, String) -> Unit) {
    val container = LocalAppContainer.current
    var attempt by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    val image by produceState<android.graphics.Bitmap?>(null, certificate.id, attempt) {
        failed = false
        value = try {
            val bytes = container.admin.download("/api/v1/files/${requireNotNull(certificate.fileKey)}").bytes
            withContext(Dispatchers.Default) {
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                options.inJustDecodeBounds = false
                options.inSampleSize = 1
                while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 2400) {
                    options.inSampleSize *= 2
                }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            }
        } catch (_: ApiException) { null }
        failed = value == null
    }
    if (image == null) {
        if (failed) OutlinedButton(onClick = { attempt++ }) { Text(stringResource(R.string.common_retry)) }
        else LinearProgressIndicator(Modifier.fillMaxWidth())
        return
    }
    Image(image!!.asImageBitmap(), stringResource(R.string.cert_image), Modifier.fillMaxWidth().heightIn(max = 600.dp),
        contentScale = ContentScale.Fit)
    var reason by rememberSaveable(certificate.id) { mutableStateOf("") }
    FormField(reason, { if (it.length <= 500) reason = it }, stringResource(R.string.cert_reason))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { decide(certificate.id, Decision.APPROVE, "") }, enabled = !busy) {
            Text(stringResource(R.string.admin_approve))
        }
        OutlinedButton(onClick = { decide(certificate.id, Decision.REJECT, reason) }, enabled = !busy && reason.isNotBlank()) {
            Text(stringResource(R.string.admin_reject))
        }
    }
}
