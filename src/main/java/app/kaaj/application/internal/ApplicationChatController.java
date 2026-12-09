package app.kaaj.application.internal;

import app.kaaj.shared.CursorPage;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/applications/{id}/messages")
class ApplicationChatController {
    record SendMessage(@NotBlank @Size(max = 2000) String text) {}

    private final ApplicationChat chat;

    ApplicationChatController(ApplicationChat chat) {
        this.chat = chat;
    }

    @GetMapping
    CursorPage<ApplicationChat.Message> history(@PathVariable UUID id, @RequestParam(required = false) String cursor,
                                                @RequestParam(defaultValue = "30") int size) {
        return chat.history(id, cursor, size);
    }

    @PostMapping
    ApplicationChat.Message send(@PathVariable UUID id, @RequestHeader("Idempotency-Key") UUID key,
                                 @Valid @RequestBody SendMessage body) {
        return chat.send(id, key, body.text());
    }
}
