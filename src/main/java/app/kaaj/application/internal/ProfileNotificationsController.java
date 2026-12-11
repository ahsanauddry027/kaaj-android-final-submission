package app.kaaj.application.internal;

import app.kaaj.shared.CursorPage;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ProfileNotificationsController {
    record Seen(@NotEmpty @Size(max = 50) List<@NotNull UUID> ids) {}

    private final ProfileNotificationService notifications;

    ProfileNotificationsController(ProfileNotificationService notifications) {
        this.notifications = notifications;
    }

    @GetMapping({"/api/v1/notifications", "/api/v1/me/application-updates"})
    CursorPage<ProfileNotificationService.Notification> page(@RequestParam(required = false) String cursor,
                                                            @RequestParam(defaultValue = "20") int size) {
        return notifications.page(cursor, size);
    }

    @GetMapping("/api/v1/notifications/unread")
    boolean unread() {
        return notifications.hasUnread();
    }

    @PostMapping("/api/v1/notifications/seen")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void seen(@Valid @RequestBody Seen seen) {
        notifications.markSeen(seen.ids());
    }
}
