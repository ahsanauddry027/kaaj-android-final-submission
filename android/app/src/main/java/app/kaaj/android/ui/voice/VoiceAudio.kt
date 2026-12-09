package app.kaaj.android.ui.voice

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.SystemClock
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal object VoiceAudio {
    private const val RATE = 16000
    private const val MAX_BYTES = 30 * RATE * 2

    @SuppressLint("MissingPermission") // The record button requests permission before starting.
    suspend fun record(stop: AtomicBoolean): ByteArray = withContext(Dispatchers.IO) {
        val input = AudioFormat.CHANNEL_IN_MONO
        val pcm = AudioFormat.ENCODING_PCM_16BIT
        val minimum = AudioRecord.getMinBufferSize(RATE, input, pcm)
        check(minimum > 0)
        val recorder = AudioRecord(MediaRecorder.AudioSource.MIC, RATE, input, pcm, maxOf(minimum, 8192))
        try {
            recorder.startRecording()
            check(recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING)
            val samples = ByteArrayOutputStream()
            val chunk = ByteArray(2048)
            val deadline = SystemClock.elapsedRealtime() + 30_000
            while (!stop.get() && samples.size() < MAX_BYTES && SystemClock.elapsedRealtime() < deadline) {
                ensureActive()
                val read = recorder.read(chunk, 0, minOf(chunk.size, MAX_BYTES - samples.size()), AudioRecord.READ_NON_BLOCKING)
                check(read >= 0)
                if (read == 0) delay(15) else samples.write(chunk, 0, read)
            }
            check(samples.size() >= 3200)
            wav(samples.toByteArray())
        } finally {
            recorder.release()
        }
    }

    internal fun wav(pcm: ByteArray): ByteArray = ByteBuffer.allocate(44 + pcm.size).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray()).putInt(36 + pcm.size)
        put("WAVEfmt ".toByteArray()).putInt(16)
        putShort(1).putShort(1)
        putInt(RATE).putInt(RATE * 2)
        putShort(2).putShort(16)
        put("data".toByteArray()).putInt(pcm.size)
        put(pcm)
    }.array()

    suspend fun play(wav: ByteArray) = withContext(Dispatchers.IO) {
        val size = wav.size - 44
        check(size in 3200..MAX_BYTES)
        val player = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setBufferSizeInBytes(size).setTransferMode(AudioTrack.MODE_STATIC).build()
        try {
            check(player.write(wav, 44, size) == size)
            player.play()
            val deadline = SystemClock.elapsedRealtime() + size * 1000L / (RATE * 2) + 1500
            while (player.playbackHeadPosition < size / 2 && SystemClock.elapsedRealtime() < deadline) delay(50)
        } finally {
            player.release()
        }
    }
}
