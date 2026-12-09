package app.kaaj.job.internal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/me/voice-profile")
class VoiceSuggestionController {
    record Introduction(@NotBlank @Size(max = 2000) String transcript) {}
    private final VoiceTranscriber speech;
    private final VoiceSuggestions suggestions;

    VoiceSuggestionController(VoiceTranscriber speech, VoiceSuggestions suggestions) {
        this.speech = speech;
        this.suggestions = suggestions;
    }

    @PostMapping(path = "/transcribe", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    VoiceSuggestions.Draft transcribe(@RequestParam MultipartFile audio, @RequestParam String language) throws IOException {
        return suggestions.from(speech.transcribe(audio.getBytes(), language));
    }

    @PostMapping("/suggestions")
    VoiceSuggestions.Draft suggestions(@Valid @RequestBody Introduction input) {
        return suggestions.from(input.transcript());
    }
}
