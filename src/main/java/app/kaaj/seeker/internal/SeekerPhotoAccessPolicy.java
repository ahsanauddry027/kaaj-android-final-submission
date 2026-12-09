package app.kaaj.seeker.internal;

import app.kaaj.shared.FileAccessPolicy;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
class SeekerPhotoAccessPolicy implements FileAccessPolicy {
    private final SeekerProfileRepository profiles;

    SeekerPhotoAccessPolicy(SeekerProfileRepository profiles) {
        this.profiles = profiles;
    }

    @Override
    public Optional<Boolean> canRead(String key, Viewer viewer) {
        if (!key.startsWith("photo-") || !profiles.existsByUserIdAndPhotoKey(viewer.userId(), key)) {
            return Optional.empty();
        }
        return Optional.of(true);
    }
}
