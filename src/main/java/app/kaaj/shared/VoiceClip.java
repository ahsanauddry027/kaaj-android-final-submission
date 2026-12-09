package app.kaaj.shared;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/** The recorder writes mono, 16 kHz, 16-bit PCM with a standard 44-byte WAV header. */
public final class VoiceClip {
    private VoiceClip() {}

    /** Ignore silence and brief microphone clicks before asking the recognizer for words. */
    public static boolean hasSignal(byte[] validatedClip) {
        var samples = ByteBuffer.wrap(validatedClip).order(ByteOrder.LITTLE_ENDIAN);
        int audible = 0;
        for (int i = 44; i < validatedClip.length; i += 2) {
            if (Math.abs((int) samples.getShort(i)) > 100 && ++audible >= 160) return true;
        }
        return false;
    }

    public static void validate(byte[] clip) {
        if (clip.length < 44 + 3200 || clip.length > 44 + 30 * 32000 || clip.length % 2 != 0) {
            throw KaajException.badRequest("voice.invalid-audio");
        }
        var wav = ByteBuffer.wrap(clip).order(ByteOrder.LITTLE_ENDIAN);
        var header = new String(clip, 0, 44, StandardCharsets.ISO_8859_1);
        if (!header.startsWith("RIFF") || !header.startsWith("WAVEfmt ", 8) || !header.startsWith("data", 36)
                || wav.getInt(4) != clip.length - 8 || wav.getInt(16) != 16 || wav.getShort(20) != 1
                || wav.getShort(22) != 1 || wav.getInt(24) != 16000 || wav.getInt(28) != 32000
                || wav.getShort(32) != 2 || wav.getShort(34) != 16 || wav.getInt(40) != clip.length - 44) {
            throw KaajException.badRequest("voice.invalid-audio");
        }
    }
}
