package app.kaaj.android.ui.voice

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceAudioTest {
    @Test fun recordingKeepsOriginalSamplesInMono16kHzWav() {
        val samples = ByteArray(3200) { it.toByte() }
        val clip = VoiceAudio.wav(samples)
        val header = ByteBuffer.wrap(clip).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals("RIFF", String(clip, 0, 4, Charsets.US_ASCII))
        assertEquals(clip.size - 8, header.getInt(4))
        assertEquals(1, header.getShort(22).toInt())
        assertEquals(16000, header.getInt(24))
        assertEquals(16, header.getShort(34).toInt())
        assertEquals(samples.size, header.getInt(40))
        assertArrayEquals(samples, clip.copyOfRange(44, clip.size))
    }
}
