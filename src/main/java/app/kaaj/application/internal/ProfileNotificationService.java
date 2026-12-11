package app.kaaj.application.internal;

import app.kaaj.identity.CurrentUser;
import app.kaaj.shared.Cursor;
import app.kaaj.shared.CursorPage;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
class ProfileNotificationService {
    record Notification(UUID id, UUID applicationId, ApplicationStatus status, Instant at,
                        String titleBn, String titleEn, String employerName, String applicantName) {}

    private final ProfileNotificationStore store;
    private final CurrentUser user;

    ProfileNotificationService(ProfileNotificationStore store, CurrentUser user) {
        this.store = store;
        this.user = user;
    }

    CursorPage<Notification> page(String cursor, int size) {
        int limit = Math.clamp(size, 1, 50);
        var before = cursor == null ? null : Cursor.decode(cursor);
        var items = store.list(user.id(), before, limit + 1);
        if (items.size() <= limit) return new CursorPage<>(items, null);
        var last = items.get(limit - 1);
        return new CursorPage<>(items.subList(0, limit), new Cursor(last.at(), last.id()).encode());
    }

    boolean hasUnread() {
        return store.hasUnread(user.id());
    }

    void markSeen(List<UUID> ids) {
        store.markSeen(user.id(), ids);
    }
}
