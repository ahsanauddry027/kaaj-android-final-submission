package app.kaaj.application.internal;

import app.kaaj.shared.Cursor;
import app.kaaj.application.internal.ProfileNotificationService.Notification;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class ProfileNotificationStore {
    private final JdbcClient jdbc;

    ProfileNotificationStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    List<Notification> list(UUID recipient, Cursor before, int limit) {
        String sql = """
                SELECT id, application_id, to_status, created_at, title_bn, title_en, employer_name, applicant_name
                FROM profile_notification WHERE recipient_id = :user
                """;
        if (before != null) sql += " AND (created_at, id) < (:at, :id)";
        var query = jdbc.sql(sql + " ORDER BY created_at DESC, id DESC LIMIT :limit")
                .param("user", recipient).param("limit", limit);
        if (before != null) {
            query = query.param("at", before.at().atOffset(ZoneOffset.UTC)).param("id", before.id());
        }
        return query.query((rs, row) -> new Notification(
                rs.getObject("id", UUID.class), rs.getObject("application_id", UUID.class),
                ApplicationStatus.valueOf(rs.getString("to_status")), rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getString("title_bn"), rs.getString("title_en"), rs.getString("employer_name"), rs.getString("applicant_name")
        )).list();
    }

    boolean hasUnread(UUID recipient) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM profile_notification WHERE recipient_id = :user AND NOT notification_seen)")
                .param("user", recipient).query(Boolean.class).single();
    }

    void markSeen(UUID recipient, List<UUID> ids) {
        jdbc.sql("""
                UPDATE application_event e SET notification_seen = true
                WHERE NOT e.notification_seen AND e.id IN (
                    SELECT id FROM profile_notification WHERE recipient_id = :user AND id IN (:ids))
                """).param("user", recipient).param("ids", ids).update();
    }
}
