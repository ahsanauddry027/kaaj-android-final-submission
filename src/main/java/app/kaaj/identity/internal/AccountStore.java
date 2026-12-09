package app.kaaj.identity.internal;

import app.kaaj.identity.Role;
import app.kaaj.shared.CursorPage;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class AccountStore {
    private final JdbcClient jdbc;

    AccountStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    CursorPage<AdminAccounts.Account> list(String search, UUID after, int size) {
        int limit = Math.clamp(size, 1, 100);
        var rows = jdbc.sql("""
                SELECT u.id, u.email, u.role, coalesce(e.name, s.display_name) AS name
                FROM app_user u
                LEFT JOIN employer e ON e.owner_id = u.id
                LEFT JOIN seeker_profile s ON s.user_id = u.id
                WHERE u.role IN ('EMPLOYER', 'SEEKER')
                  AND (CAST(:after AS uuid) IS NULL OR u.id > :after)
                  AND (strpos(lower(u.email), lower(:q)) > 0
                       OR strpos(lower(coalesce(e.name, s.display_name)), lower(:q)) > 0)
                ORDER BY u.id LIMIT :limit
                """).param("q", search.strip()).param("after", after).param("limit", limit + 1)
                .query((r, i) -> new AdminAccounts.Account(r.getObject("id", UUID.class), r.getString("email"),
                        Role.valueOf(r.getString("role")), r.getString("name"))).list();
        return rows.size() > limit ? new CursorPage<>(rows.subList(0, limit), rows.get(limit - 1).id().toString())
                : new CursorPage<>(rows, null);
    }

    Optional<AdminAccounts.Account> lockAccount(UUID id) {
        return jdbc.sql("SELECT email, role FROM app_user WHERE id = ? FOR UPDATE").param(id)
                .query((r, i) -> new AdminAccounts.Account(id, r.getString("email"), Role.valueOf(r.getString("role")), null))
                .optional();
    }

    /** Returns final file keys from the deleted rows so concurrent replacements cannot leave a file behind. */
    List<String> delete(AdminAccounts.Account user) {
        var keys = new ArrayList<String>();
        for (String sql : List.of(
                "DELETE FROM skill_certificate WHERE seeker_id = ? RETURNING file_key",
                "DELETE FROM seeker_voice_profile WHERE seeker_id = ? RETURNING audio_key",
                "DELETE FROM seeker_profile WHERE user_id = ? RETURNING photo_key",
                "DELETE FROM employer WHERE owner_id = ? RETURNING document_key")) {
            jdbc.sql(sql).param(user.id()).query((r, i) -> r.getString(1)).list().stream()
                    .filter(java.util.Objects::nonNull).forEach(keys::add);
        }
        jdbc.sql("DELETE FROM email_code WHERE email = ?").param(user.email()).update();
        jdbc.sql("DELETE FROM app_user WHERE id = ?").param(user.id()).update();
        return keys;
    }
}
