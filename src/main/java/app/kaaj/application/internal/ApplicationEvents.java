package app.kaaj.application.internal;

import app.kaaj.application.internal.ApplicationStatus.Actor;
import app.kaaj.shared.Cursor;
import app.kaaj.shared.UuidV7;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** The timeline of an application ({@code application_event}): every status change, who made it and a note. */
@Component
class ApplicationEvents {

    record Event(ApplicationStatus fromStatus, ApplicationStatus toStatus, Actor actor, String note, Instant at) {
    }

    record Decision(UUID id, UUID applicationId, UUID jobId, ApplicationStatus status, Instant at) {
    }

    private final JdbcClient jdbc;

    ApplicationEvents(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    void record(UUID applicationId, ApplicationStatus from, ApplicationStatus to, Actor actor, String note, Instant now) {
        UUID eventId = UuidV7.next();
        jdbc.sql("""
                        INSERT INTO application_event (id, application_id, from_status, to_status, actor, note, created_at)
                        VALUES (:id, :application, :from, :to, :actor, :note, :at)""")
                .param("id", eventId)
                .param("application", applicationId)
                .param("from", from == null ? null : from.name())
                .param("to", to.name())
                .param("actor", actor.name())
                .param("note", note == null || note.isBlank() ? null : note.trim())
                .param("at", OffsetDateTime.ofInstant(now, ZoneOffset.UTC))
                .update();
        if (actor == Actor.EMPLOYER) {
            jdbc.sql("""
                    insert into push_delivery(device_id, event_id)
                    select d.id, ? from application a join push_device d on d.seeker_id = a.seeker_id
                    where a.id = ?
                    """).param(eventId).param(applicationId).update();
        }
    }

    List<Decision> decisions(UUID seekerId, Cursor before, int limit) {
        String sql = """
                SELECT e.id, e.application_id, a.job_id, e.to_status, e.created_at
                FROM application_event e JOIN application a ON a.id = e.application_id
                WHERE a.seeker_id = :seeker AND e.actor = 'EMPLOYER'
                """;
        if (before != null) sql += " AND (e.created_at, e.id) < (:at, :id)";
        var query = jdbc.sql(sql + " ORDER BY e.created_at DESC, e.id DESC LIMIT :limit")
                .param("seeker", seekerId).param("limit", limit);
        if (before != null) {
            query = query.param("at", OffsetDateTime.ofInstant(before.at(), ZoneOffset.UTC)).param("id", before.id());
        }
        return query.query((rs, row) -> new Decision(rs.getObject("id", UUID.class),
                rs.getObject("application_id", UUID.class), rs.getObject("job_id", UUID.class),
                ApplicationStatus.valueOf(rs.getString("to_status")),
                rs.getObject("created_at", OffsetDateTime.class).toInstant())).list();
    }

    List<Event> timeline(UUID applicationId) {
        return jdbc.sql("""
                        SELECT from_status, to_status, actor, note, created_at FROM application_event
                        WHERE application_id = :application ORDER BY created_at, id""")
                .param("application", applicationId)
                .query((rs, n) -> new Event(
                        rs.getString("from_status") == null ? null : ApplicationStatus.valueOf(rs.getString("from_status")),
                        ApplicationStatus.valueOf(rs.getString("to_status")),
                        Actor.valueOf(rs.getString("actor")),
                        rs.getString("note"),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant()))
                .list();
    }
}
