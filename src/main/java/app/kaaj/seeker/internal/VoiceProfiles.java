package app.kaaj.seeker.internal;

import app.kaaj.shared.FileAccessPolicy;
import app.kaaj.shared.FileKind;
import app.kaaj.shared.FileStore;
import app.kaaj.shared.KaajException;
import app.kaaj.shared.Taxonomy;
import app.kaaj.shared.VoiceClip;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class VoiceProfiles implements FileAccessPolicy {
    record Preferences(String transcript, UUID occupationId, String shift, Integer monthlyMinimum) {}

    private final VoiceProfileRepository profiles;
    private final FileStore files;
    private final Taxonomy taxonomy;

    VoiceProfiles(VoiceProfileRepository profiles, FileStore files, Taxonomy taxonomy) {
        this.profiles = profiles;
        this.files = files;
        this.taxonomy = taxonomy;
    }

    VoiceProfileRepository.Profile get(UUID user) {
        return profiles.get(user);
    }

    @Transactional
    public VoiceProfileRepository.Profile save(UUID user, Preferences prefs, byte[] clip) {
        if (prefs.occupationId() != null && taxonomy.occupation(prefs.occupationId()).isEmpty())
            throw KaajException.badRequest("seeker.occupation.unknown");
        if (prefs.shift() != null && !Set.of("DAY", "NIGHT", "ROTATING", "FLEXIBLE").contains(prefs.shift()))
            throw KaajException.badRequest("seeker.shift.unknown");
        if (prefs.monthlyMinimum() != null && (prefs.monthlyMinimum() < 1 || prefs.monthlyMinimum() > 10_000_000))
            throw KaajException.badRequest("voice.invalid-wage");
        String transcript = prefs.transcript() == null ? "" : prefs.transcript().strip();
        if (transcript.length() > 2000) throw KaajException.badRequest("voice.transcript-too-long");
        if (clip != null) VoiceClip.validate(clip);
        String previous = profiles.lock(user).orElse(null);
        String key = previous;
        if (clip != null) {
            key = files.store(FileKind.VOICE, clip, "introduction.wav").key();
            files.replaceOnCommit(key, previous);
        }
        profiles.save(user, key, transcript, prefs.occupationId(), prefs.shift(), prefs.monthlyMinimum());
        return profiles.get(user);
    }

    @Override
    public Optional<Boolean> canRead(String key, Viewer viewer) {
        if (!key.startsWith("voice-")) return Optional.empty();
        return Optional.of(key.equals(profiles.get(viewer.userId()).audioKey()));
    }
}
