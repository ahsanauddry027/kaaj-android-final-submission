package app.kaaj.android.data

import app.kaaj.android.data.model.VoicePreferences
import app.kaaj.android.data.net.KaajApi
import app.kaaj.android.data.net.Network
import app.kaaj.android.data.net.apiCall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

class VoiceRepository(private val api: KaajApi) {
    suspend fun get() = apiCall { api.voiceProfile() }
    suspend fun suggest(text: String) = apiCall { api.voiceSuggestions(mapOf("transcript" to text)) }
    suspend fun transcribe(clip: ByteArray, language: String) = apiCall {
        api.transcribe(audio(clip), language.toRequestBody("text/plain".toMediaType()))
    }
    suspend fun save(prefs: VoicePreferences, clip: ByteArray?) = apiCall {
        val fields = Network.json.encodeToString(prefs).toRequestBody("application/json".toMediaType())
        api.saveVoice(fields, clip?.let(::audio))
    }
    suspend fun recording(key: String) = withContext(Dispatchers.IO) {
        apiCall { api.fileContent(key).use { it.bytes() } }
    }
    private fun audio(clip: ByteArray) = MultipartBody.Part.createFormData(
        "audio", "introduction.wav", clip.toRequestBody("audio/wav".toMediaType()))
}
