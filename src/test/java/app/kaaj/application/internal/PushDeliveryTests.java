package app.kaaj.application.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import app.kaaj.shared.KaajException;
import java.io.IOException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(properties = {"DB_PASSWORD=unused", "kaaj.push.initial-delay-ms=3600000"})
@ActiveProfiles("dev")
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class PushDeliveryTests {
    @Container @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18");

    @Autowired ApplicationService applications;
    @Autowired PushService push;
    @Autowired PushDevices devices;
    @Autowired JdbcClient jdbc;
    @MockitoBean FirebaseSender sender;

    private UUID user(String name) {
        return jdbc.sql("select id from app_user where email = ?").param(name + "@demo.kaaj").query(UUID.class).single();
    }

    private UUID interview(UUID seeker) {
        UUID id = jdbc.sql("select id from application where seeker_id = ? and status = 'SHORTLISTED'")
                .param(seeker).query(UUID.class).single();
        applications.decide(user("karim"), id, ApplicationStatus.INTERVIEW, null,
                java.time.Instant.now().plusSeconds(86400), "Workshop");
        return id;
    }

    @Test
    void newDecisionsReachOnlyRegisteredDevicesAndRepeatedRegistrationIsIdempotent() throws Exception {
        UUID seeker = user("rahim"), device = UUID.randomUUID(), other = user("sumi");
        when(sender.enabled()).thenReturn(true);
        when(sender.send(any())).thenReturn(true);
        push.register(seeker, seeker, device, "old-token");
        push.register(seeker, seeker, device, "new-token");
        push.register(other, other, UUID.randomUUID(), "another-device");
        assertThat(devices.claim()).isEmpty(); // No replay of the seeded shortlist.
        assertThatThrownBy(() -> push.register(other, seeker, device, "bad")).isInstanceOf(KaajException.class);
        push.remove(other, device);
        UUID application = interview(seeker);
        push.dispatch();
        var sent = ArgumentCaptor.forClass(PushDevices.Delivery.class);
        verify(sender).send(sent.capture());
        var message = sent.getValue();
        assertThat(message.token()).isEqualTo("new-token");
        assertThat(message.seeker()).isEqualTo(seeker);
        assertThat(message.application()).isEqualTo(application);
        assertThat(message.status()).isEqualTo("INTERVIEW");
        assertThat(devices.claim()).isEmpty();
    }

    @Test
    void accountSwitchOrOptOutDiscardsQueuedSends() {
        UUID first = user("rahim"), second = user("sumi"), binding = UUID.randomUUID();
        when(sender.enabled()).thenReturn(true);
        push.register(first, first, binding, "shared-phone");
        interview(first);
        assertThat(jdbc.sql("select count(*) from push_delivery").query(Integer.class).single()).isOne();
        UUID replacement = UUID.randomUUID();
        push.register(second, second, replacement, "shared-phone");
        assertThat(devices.claim()).isEmpty();
        push.remove(second, replacement);
        assertThat(jdbc.sql("select count(*) from push_device").query(Integer.class).single()).isZero();
    }

    @Test
    void retryKeepsTheDecisionAndUnregisteredTokenIsRetired() throws Exception {
        UUID seeker = user("rahim");
        when(sender.enabled()).thenReturn(true);
        when(sender.send(any())).thenThrow(new IOException("temporarily offline")).thenReturn(false);
        push.register(seeker, seeker, UUID.randomUUID(), "retired");
        interview(seeker);
        push.dispatch();
        assertThat(devices.claim()).isEmpty();
        assertThat(jdbc.sql("select attempts from push_delivery").query(Integer.class).single()).isOne();
        jdbc.sql("update push_delivery set next_attempt = now()").update();
        push.dispatch();
        assertThat(jdbc.sql("select count(*) from push_device").query(Integer.class).single()).isZero();
        assertThat(jdbc.sql("select count(*) from push_delivery").query(Integer.class).single()).isZero();
    }
}
