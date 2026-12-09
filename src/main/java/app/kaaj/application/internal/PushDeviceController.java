package app.kaaj.application.internal;

import app.kaaj.identity.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me/push-devices")
class PushDeviceController {
    record Registration(@NotNull UUID seekerId, @NotBlank @Size(max = 4096) String token) {}

    private final CurrentUser user;
    private final PushService push;

    PushDeviceController(CurrentUser user, PushService push) {
        this.user = user;
        this.push = push;
    }

    @PutMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void register(@PathVariable UUID id, @Valid @RequestBody Registration body) {
        push.register(user.id(), body.seekerId(), id, body.token());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@PathVariable UUID id) {
        push.remove(user.id(), id);
    }
}
