package app.kaaj.android.ui.voice

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import app.kaaj.android.R
import app.kaaj.android.data.model.Shift
import app.kaaj.android.data.model.VoiceProfile
import app.kaaj.android.ui.common.ChoiceChips
import app.kaaj.android.ui.common.ErrorState
import app.kaaj.android.ui.common.FormField
import app.kaaj.android.ui.common.KaajTopBar
import app.kaaj.android.ui.common.LoadingBox
import app.kaaj.android.ui.common.LocalAppContainer
import app.kaaj.android.ui.common.SectionCard
import app.kaaj.android.ui.common.SingleTermPicker
import app.kaaj.android.ui.common.errorText
import app.kaaj.android.ui.common.isBangla
import app.kaaj.android.ui.common.label
import kotlinx.coroutines.launch

@Composable
fun VoiceProfileScreen(onBack: () -> Unit, onJobs: (VoiceProfile) -> Unit) {
    val container = LocalAppContainer.current
    val vm: VoiceProfileViewModel = viewModel { VoiceProfileViewModel(container.voice, container.taxonomy) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val bangla = isBangla()
    var language by rememberSaveable { mutableStateOf(if (bangla) "bn" else "en") }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) vm.record(language) else vm.notice = R.string.voice_permission
    }
    LifecycleStartEffect(vm) { onStopOrDispose { vm.stopAudio() } }
    val ready = vm.stage == Stage.READY
    Scaffold(topBar = { KaajTopBar(stringResource(R.string.voice_title), onBack) }) { padding ->
        when (vm.stage) {
            Stage.LOAD -> LoadingBox(Modifier.padding(padding))
            Stage.LOAD_ERROR -> vm.error?.let { ErrorState(it, vm::load, Modifier.padding(padding)) }
            else -> Column(Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState())
                .padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.voice_hint))
                Text(stringResource(R.string.voice_language), style = MaterialTheme.typography.labelLarge)
                ChoiceChips(listOf("bn", "en"), language, { if (it == "bn") "বাংলা" else "English" },
                    { if (ready) language = it })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = ready || vm.stage == Stage.RECORD, onClick = {
                        if (vm.stage == Stage.RECORD) vm.stopAudio()
                        else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
                            vm.record(language)
                        else permission.launch(Manifest.permission.RECORD_AUDIO)
                    }) {
                        Text(stringResource(when {
                            vm.stage == Stage.RECORD -> R.string.voice_stop
                            vm.hasClip -> R.string.voice_replace
                            else -> R.string.voice_record
                        }))
                    }
                    if (vm.hasClip) OutlinedButton(enabled = ready || vm.stage == Stage.PLAY,
                        onClick = { if (vm.stage == Stage.PLAY) vm.stopAudio() else vm.play() }) {
                        Text(stringResource(if (vm.stage == Stage.PLAY) R.string.voice_stop_play else R.string.voice_play))
                    }
                }
                if (vm.stage == Stage.TRANSCRIBE) Text(stringResource(R.string.voice_transcribing))
                if (vm.stage == Stage.SUGGEST || vm.stage == Stage.SAVE) Text(stringResource(R.string.voice_working))
                vm.notice?.let { Text(stringResource(it)) }
                vm.error?.let { Text(errorText(it), color = MaterialTheme.colorScheme.error) }
                if (ready && vm.hasDraftClip && (vm.error != null || vm.text.isBlank())) {
                    TextButton(onClick = { vm.retryTranscription(language) }) { Text(stringResource(R.string.voice_retry)) }
                }
                FormField(vm.text, { if (it.length <= 2000) vm.text = it }, stringResource(R.string.voice_text),
                    singleLine = false, minLines = 2, enabled = ready)
                TextButton(onClick = vm::suggest, enabled = ready && vm.text.isNotBlank()) {
                    Text(stringResource(R.string.voice_suggest))
                }
                if (ready) {
                    SectionCard(title = stringResource(R.string.voice_review)) {
                        SingleTermPicker(vm.terms, vm.occupation, stringResource(R.string.job_category),
                            stringResource(R.string.job_category_placeholder), { vm.occupation = it })
                        Text(stringResource(R.string.job_shift_label))
                        ChoiceChips(listOf(null) + Shift.entries, vm.shift,
                            { it?.label() ?: stringResource(R.string.search_any_shift) }, { vm.shift = it })
                        FormField(vm.wage, { vm.wage = it }, stringResource(R.string.search_wage_min),
                            keyboardType = KeyboardType.Number,
                            error = if (vm.validWage) null else stringResource(R.string.voice_wage_error))
                    }
                }
                Button(onClick = { scope.launch { vm.save()?.let(onJobs) } }, modifier = Modifier.fillMaxWidth(),
                    enabled = ready && vm.validWage && (vm.hasClip || vm.text.isNotBlank() || vm.occupation != null ||
                            vm.shift != null || vm.wage.isNotBlank())) {
                    Text(stringResource(R.string.voice_save))
                }
            }
        }
    }
}
