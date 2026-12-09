package app.kaaj.application.internal;

import app.kaaj.shared.KaajException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class PushDevices {
    record Delivery(UUID device, UUID event, UUID seeker, UUID application, String status, String token, int attempt) {}

    private final JdbcClient jdbc;

    PushDevices(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public void register(UUID seeker, UUID device, String token) {
        // Registration can race a re-login on the same installation. Transfer the token and discard old queued sends.
        jdbc.sql("select pg_advisory_xact_lock(hashtextextended(?, 0))").param(token).query((rs, n) -> true).single();
        jdbc.sql("delete from push_device where token = ? and id <> ?").param(token).param(device).update();
        int changed = jdbc.sql("""
                insert into push_device (id, seeker_id, token) values (?, ?, ?)
                on conflict (id) do update set token = excluded.token
                where push_device.seeker_id = excluded.seeker_id
                """).param(device).param(seeker).param(token).update();
        if (changed == 0) throw KaajException.forbidden("error.forbidden");
    }

    void remove(UUID seeker, UUID device) {
        jdbc.sql("delete from push_device where id = ? and seeker_id = ?").param(device).param(seeker).update();
    }

    Optional<Delivery> claim() {
        return jdbc.sql("""
                with due as (
                  select device_id, event_id from push_delivery where next_attempt <= now()
                  order by next_attempt, event_id limit 1 for update skip locked
                ), claimed as (
                  update push_delivery p set attempts = attempts + 1, next_attempt = now() + interval '2 minutes'
                  from due where (p.device_id,p.event_id) = (due.device_id,due.event_id)
                  returning p.*
                )
                select d.id, e.id, d.seeker_id, a.id, e.to_status, d.token, c.attempts from claimed c
                join push_device d on d.id = c.device_id join application_event e on e.id = c.event_id
                join application a on a.id = e.application_id and a.seeker_id = d.seeker_id
                """).query((rs, n) -> new Delivery(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class),
                        rs.getObject(3, UUID.class), rs.getObject(4, UUID.class), rs.getString(5),
                        rs.getString(6), rs.getInt(7))).optional();
    }

    void delivered(Delivery item) {
        jdbc.sql("delete from push_delivery where device_id = ? and event_id = ? and attempts = ?")
                .param(item.device()).param(item.event()).param(item.attempt()).update();
    }

    void invalidToken(Delivery item) {
        jdbc.sql("delete from push_device where id = ? and token = ?").param(item.device()).param(item.token()).update();
    }

    void retry(Delivery item) {
        int seconds = Math.min(3600, 60 << Math.min(6, item.attempt() - 1));
        jdbc.sql("""
                update push_delivery set next_attempt = now() + make_interval(secs => ?)
                where device_id = ? and event_id = ? and attempts = ?
                """).param(seconds).param(item.device()).param(item.event()).param(item.attempt()).update();
    }

    void expireOld() {
        jdbc.sql("""
                delete from push_delivery p using application_event e
                where e.id = p.event_id and e.created_at < now() - interval '1 day'
                """).update();
    }
}
