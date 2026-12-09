package app.kaaj.android.ui.voice

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kaaj.android.R
import app.kaaj.android.data.TaxonomyRepository
import app.kaaj.android.data.VoiceRepository
import app.kaaj.android.data.model.Shift
import app.kaaj.android.data.model.Term
import app.kaaj.android.data.model.VoicePreferences
import app.kaaj.android.data.model.VoiceProfile
import app.kaaj.android.data.net.ApiException
import app.kaaj.android.domain.WholeNumber
import app.kaaj.android.ui.common.TermSearch
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal enum class Stage { LOAD, LOAD_ERROR, READY, RECORD, TRANSCRIBE, SUGGEST, PLAY, SAVE }

internal class VoiceProfileViewModel(private val voice: VoiceRepository, taxonomy: TaxonomyRepository) : ViewModel() {
    val terms = TermSearch(viewModelScope, taxonomy::occupations)
    var stage by mutableStateOf(Stage.LOAD)
        private set
    var text by mutableStateOf("")
    var occupation by mutableStateOf<Term?>(null)
    var shift by mutableStateOf<Shift?>(null)
    var wage by mutableStateOf("")
    var error by mutableStateOf<ApiException?>(null)
        private set
    var notice by mutableStateOf<Int?>(null)
    private var savedKey by mutableStateOf<String?>(null)
    private var newClip by mutableStateOf<ByteArray?>(null)
    val hasClip get() = newClip != null || savedKey != null
    val hasDraftClip get() = newClip != null
    private val stop = AtomicBoolean(false)
    private var playback: Job? = null
    private val amount get() = (WholeNumber.parse(wage) as? WholeNumber.Value)?.number
    val validWage get() = wage.isBlank() || amount in 1L..10_000_000L

    init { load() }

    fun load() {
        stage = Stage.LOAD
        viewModelScope.launch {
            try {
                val profile = voice.get()
                savedKey = profile.audioKey
                review(profile)
                stage = Stage.READY
            } catch (e: ApiException) {
                error = e
                stage = Stage.LOAD_ERROR
            }
        }
    }

    private fun review(profile: VoiceProfile) {
        text = profile.transcript
        occupation = profile.occupation
        shift = profile.shift
        wage = profile.monthlyMinimum?.toString().orEmpty()
        terms.clear()
        error = null
    }

    fun record(language: String) {
        if (stage != Stage.READY) return
        stage = Stage.RECORD
        stop.set(false)
        error = null
        notice = null
        viewModelScope.launch {
            try {
                newClip = VoiceAudio.record(stop)
                review(VoiceProfile())
                transcribeDraft(language)
            } catch (e: CancellationException) {
                throw e
            } catch (_: RuntimeException) {
                notice = R.string.voice_audio_error
            } finally { stage = Stage.READY }
        }
    }

    fun stopAudio() {
        stop.set(true)
        playback?.cancel()
    }

    private suspend fun transcribeDraft(language: String) {
        val clip = newClip ?: return
        stage = Stage.TRANSCRIBE
        error = null
        notice = null
        try {
            review(voice.transcribe(clip, language))
            if (text.isBlank()) notice = R.string.voice_no_words
        } catch (e: ApiException) { error = e }
    }

    fun retryTranscription(language: String) {
        if (stage == Stage.READY) viewModelScope.launch {
            try { transcribeDraft(language) } finally { stage = Stage.READY }
        }
    }

    fun suggest() {
        if (stage != Stage.READY || text.isBlank()) return
        stage = Stage.SUGGEST
        notice = null
        viewModelScope.launch {
            try { review(voice.suggest(text)) } catch (e: ApiException) { error = e }
            finally { stage = Stage.READY }
        }
    }

    fun play() {
        if (stage != Stage.READY || !hasClip) return
        stage = Stage.PLAY
        error = null
        notice = null
        playback = viewModelScope.launch {
            try {
                val clip = newClip ?: voice.recording(checkNotNull(savedKey))
                VoiceAudio.play(clip)
            } catch (e: ApiException) { error = e }
            catch (e: CancellationException) { throw e }
            catch (_: RuntimeException) { notice = R.string.voice_audio_error }
            finally { stage = Stage.READY }
        }
    }

    suspend fun save(): VoiceProfile? {
        if (stage != Stage.READY || !validWage) return null
        stage = Stage.SAVE
        return try {
            voice.save(VoicePreferences(text.trim(), occupation?.id, shift, amount?.toInt()), newClip).also {
                savedKey = it.audioKey
                newClip = null
                review(it)
            }
        } catch (e: ApiException) { error = e; null }
        finally { stage = Stage.READY }
    }
}
