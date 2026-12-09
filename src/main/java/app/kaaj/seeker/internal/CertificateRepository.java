package app.kaaj.seeker.internal;

import app.kaaj.seeker.CertifiedSkills;
import app.kaaj.seeker.internal.SkillCertificates.Certificate;
import app.kaaj.shared.FileAccessPolicy;
import app.kaaj.shared.Term;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class CertificateRepository implements FileAccessPolicy, CertifiedSkills {
    private static final String SELECT = """
            SELECT c.*, coalesce(p.display_name, u.email) AS seeker_name, s.name_bn, s.name_en
            FROM skill_certificate c JOIN skill s ON s.id = c.skill_id
            JOIN app_user u ON u.id = c.seeker_id LEFT JOIN seeker_profile p ON p.user_id = c.seeker_id
            """;

    private final JdbcClient jdbc;

    CertificateRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static Certificate read(ResultSet row, int index) throws SQLException {
        var reviewed = row.getTimestamp("reviewed_at");
        return new Certificate(row.getObject("id", UUID.class), row.getString("seeker_name"),
                new Term(row.getObject("skill_id", UUID.class), row.getString("name_bn"), row.getString("name_en")),
                row.getString("status"), row.getString("reason"), row.getTimestamp("submitted_at").toInstant(),
                reviewed == null ? null : reviewed.toInstant(), row.getString("file_key"));
    }

    List<Certificate> mine(UUID owner) {
        return jdbc.sql(SELECT + " WHERE c.seeker_id = ? ORDER BY c.submitted_at DESC, c.id DESC")
                .param(owner).query(CertificateRepository::read).list();
    }

    List<Certificate> pending() {
        return jdbc.sql(SELECT + " WHERE c.status = 'PENDING' ORDER BY c.submitted_at, c.id")
                .query(CertificateRepository::read).list();
    }

    @Override
    public List<Term> approvedSkills(UUID owner) {
        return jdbc.sql("""
                SELECT DISTINCT s.id, s.name_bn, s.name_en FROM skill_certificate c JOIN skill s ON s.id = c.skill_id
                WHERE c.seeker_id = ? AND c.status = 'APPROVED' ORDER BY s.name_en
                """).param(owner).query((row, i) -> new Term(row.getObject("id", UUID.class),
                row.getString("name_bn"), row.getString("name_en"))).list();
    }

    Optional<Certificate> lockSubmission(UUID owner, UUID submission) {
        jdbc.sql("SELECT id FROM app_user WHERE id = ? FOR UPDATE").param(owner).query(UUID.class).single();
        return jdbc.sql(SELECT + " WHERE c.seeker_id = ? AND c.submission_id = ?")
                .params(owner, submission).query(CertificateRepository::read).optional();
    }

    Certificate insert(UUID owner, UUID submission, UUID skill, String key) {
        UUID id = jdbc.sql("""
                INSERT INTO skill_certificate(seeker_id, submission_id, skill_id, file_key)
                VALUES (?, ?, ?, ?) RETURNING id
                """).params(owner, submission, skill, key).query(UUID.class).single();
        return get(id);
    }

    Optional<Certificate> lockForReview(UUID id) {
        return jdbc.sql(SELECT + " WHERE c.id = ? FOR UPDATE OF c")
                .param(id).query(CertificateRepository::read).optional();
    }

    Certificate finishReview(UUID id, UUID reviewer, String status, String reason) {
        jdbc.sql("""
                UPDATE skill_certificate SET status = :status, reason = :reason, reviewer_id = :admin,
                    reviewed_at = now(), file_key = NULL WHERE id = :id
                """).param("status", status).param("reason", reason).param("admin", reviewer).param("id", id).update();
        return get(id);
    }

    private Certificate get(UUID id) {
        return jdbc.sql(SELECT + " WHERE c.id = ?").param(id).query(CertificateRepository::read).single();
    }

    @Override
    public Optional<Boolean> canRead(String key, Viewer viewer) {
        if (!key.startsWith("certificate-")) return Optional.empty();
        return jdbc.sql("SELECT seeker_id FROM skill_certificate WHERE file_key = ?").param(key)
                .query(UUID.class).optional().map(owner -> viewer.admin() || owner.equals(viewer.userId()));
    }
}
