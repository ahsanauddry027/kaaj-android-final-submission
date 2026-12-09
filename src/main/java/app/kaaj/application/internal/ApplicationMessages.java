package app.kaaj.application.internal;

import app.kaaj.application.internal.ApplicationChat.Message;
import app.kaaj.shared.Cursor;
import app.kaaj.shared.CursorPage;
import app.kaaj.shared.KaajException;
import app.kaaj.shared.UuidV7;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class ApplicationMessages {
    private final JdbcClient jdbc;

    ApplicationMessages(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    void lockApplication(UUID application) {
        jdbc.sql("select id from application where id = ? for share").param(application).query(UUID.class)
                .optional().orElseThrow(() -> KaajException.notFound("application.not-found"));
    }

    CursorPage<Message> history(UUID application, String cursor, int size) {
        int limit = Math.clamp(size, 1, 50);
        String sql = "select id, sender_id, body, sent_at from application_message where application_id = :application";
        if (cursor != null) sql += " and (sent_at, id) < (:at, :id)";
        var query = jdbc.sql(sql + " order by sent_at desc, id desc limit :limit")
                .param("application", application).param("limit", limit + 1);
        if (cursor != null) {
            var before = Cursor.decode(cursor);
            query = query.param("at", OffsetDateTime.ofInstant(before.at(), ZoneOffset.UTC)).param("id", before.id());
        }
        var rows = query.query(ApplicationMessages::message).list();
        if (rows.size() <= limit) return new CursorPage<>(rows, null);
        var page = rows.subList(0, limit);
        var last = page.getLast();
        return new CursorPage<>(page, new Cursor(last.sentAt(), last.id()).encode());
    }

    Message insert(UUID application, UUID sender, UUID request, String text) {
        jdbc.sql("""
                insert into application_message (id, application_id, sender_id, request_id, body)
                values (?, ?, ?, ?, ?) on conflict (application_id, sender_id, request_id) do nothing
                """).param(UuidV7.next()).param(application).param(sender).param(request).param(text).update();
        var saved = jdbc.sql("""
                select id, sender_id, body, sent_at from application_message
                where application_id = ? and sender_id = ? and request_id = ?
                """).param(application).param(sender).param(request).query(ApplicationMessages::message).single();
        if (!saved.text().equals(text)) throw KaajException.conflict("chat.retry-conflict");
        return saved;
    }

    private static Message message(ResultSet row, int index) throws SQLException {
        return new Message(row.getObject("id", UUID.class), row.getObject("sender_id", UUID.class),
                row.getString("body"), row.getObject("sent_at", OffsetDateTime.class).toInstant());
    }
}
