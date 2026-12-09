package app.kaaj.seeker.internal;

import app.kaaj.shared.Term;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class VoiceProfileRepository {
    record Profile(String audioKey, String transcript, Term occupation, String shift, Integer monthlyMinimum) {}

    private final JdbcClient jdbc;

    VoiceProfileRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Profile get(UUID user) {
        return jdbc.sql("""
                select v.audio_key, v.transcript, o.id, o.name_bn, o.name_en, v.shift, v.monthly_minimum
                from seeker_voice_profile v left join occupation o on o.id = v.occupation_id where v.seeker_id = ?
                """).param(user).query((r, i) -> new Profile(r.getString(1), r.getString(2),
                r.getObject(3) == null ? null : new Term(r.getObject(3, UUID.class), r.getString(4), r.getString(5)),
                r.getString(6), r.getObject(7, Integer.class))).optional().orElse(new Profile(null, "", null, null, null));
    }

    Optional<String> lock(UUID user) {
        jdbc.sql("insert into seeker_voice_profile(seeker_id) values (?) on conflict do nothing").param(user).update();
        return jdbc.sql("select audio_key from seeker_voice_profile where seeker_id = ? for update")
                .param(user).query((r, i) -> Optional.ofNullable(r.getString(1))).single();
    }

    void save(UUID user, String key, String transcript, UUID occupation, String shift, Integer wage) {
        jdbc.sql("""
                update seeker_voice_profile set audio_key = ?, transcript = ?, occupation_id = ?, shift = ?,
                monthly_minimum = ? where seeker_id = ?
                """).param(key).param(transcript).param(occupation).param(shift).param(wage).param(user).update();
    }
}
