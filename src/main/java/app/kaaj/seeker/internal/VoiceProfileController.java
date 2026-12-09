package app.kaaj.seeker.internal;

import app.kaaj.identity.CurrentUser;
import java.io.IOException;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/me/voice-profile")
class VoiceProfileController {
    private final VoiceProfiles profiles;
    private final CurrentUser user;

    VoiceProfileController(VoiceProfiles profiles, CurrentUser user) {
        this.profiles = profiles;
        this.user = user;
    }

    @GetMapping
    VoiceProfileRepository.Profile get() {
        return profiles.get(user.id());
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    VoiceProfileRepository.Profile save(@RequestPart("preferences") VoiceProfiles.Preferences preferences,
                                       @RequestPart(value = "audio", required = false) MultipartFile audio) throws IOException {
        return profiles.save(user.id(), preferences, audio == null ? null : audio.getBytes());
    }
}
