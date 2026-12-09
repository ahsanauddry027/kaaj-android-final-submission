package app.kaaj.job.internal;

import app.kaaj.shared.KaajException;
import app.kaaj.shared.VoiceClip;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
class VoiceTranscriber {
    private final Path executable;
    private final Path englishModel;
    private final Path banglaModel;
    private final Semaphore available = new Semaphore(1);

    VoiceTranscriber(@Value("${kaaj.voice.executable:data/voice-tools/Release/whisper-cli.exe}") Path executable,
                     @Value("${kaaj.voice.model:data/voice-tools/ggml-small-q5_1.bin}") Path englishModel,
                     @Value("${kaaj.voice.bangla-model:data/voice-tools/bengali-medium-q4_0.bin}") Path banglaModel) {
        this.executable = executable.toAbsolutePath();
        this.englishModel = englishModel.toAbsolutePath();
        this.banglaModel = banglaModel.toAbsolutePath();
    }

    String transcribe(byte[] audio, String language) {
        VoiceClip.validate(audio);
        if (!language.equals("en") && !language.equals("bn")) throw KaajException.badRequest("voice.language");
        if (!VoiceClip.hasSignal(audio)) return "";
        Path model = language.equals("bn") ? banglaModel : englishModel;
        if (!Files.isRegularFile(model) || !Files.isExecutable(executable))
            throw new KaajException(HttpStatus.SERVICE_UNAVAILABLE, "voice.unavailable");
        if (!available.tryAcquire()) throw KaajException.tooManyRequests("voice.busy");
        try {
            return run(audio, language, model);
        } catch (IOException e) {
            throw new KaajException(HttpStatus.SERVICE_UNAVAILABLE, "voice.unavailable");
        } finally {
            available.release();
        }
    }

    private String run(byte[] audio, String language, Path model) throws IOException {
        Path wav = Files.createTempFile("kaaj-intro-", ".wav");
        Path output = Path.of(wav + ".txt");
        Process cli = null;
        try {
            Files.write(wav, audio);
            cli = new ProcessBuilder(executable.toString(), "-m", model.toString(), "-l", language, "-t", "4",
                    "-ng", "-nt", "-otxt", "-of", wav.toString(), "-f", wav.toString())
                    .redirectError(ProcessBuilder.Redirect.DISCARD).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            if (!cli.waitFor(90, TimeUnit.SECONDS) || cli.exitValue() != 0 || !Files.isRegularFile(output))
                throw new KaajException(HttpStatus.SERVICE_UNAVAILABLE, "voice.unavailable");
            String text = Files.readString(output).lines().map(String::strip)
                    .collect(java.util.stream.Collectors.joining(" ")).strip();
            if (text.equalsIgnoreCase("[BLANK_AUDIO]") || text.equalsIgnoreCase("[Music]")) return "";
            return text.substring(0, Math.min(text.length(), 2000));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new KaajException(HttpStatus.SERVICE_UNAVAILABLE, "voice.unavailable");
        } finally {
            if (cli != null && cli.isAlive()) cli.destroyForcibly().onExit().join();
            Files.deleteIfExists(output);
            Files.deleteIfExists(wav);
        }
    }
}
