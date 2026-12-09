package app.kaaj;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.MailSendException;
import org.springframework.mock.web.MockHttpSession;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(properties = "DB_PASSWORD=unused")
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class EmailRegistrationFlowTests extends EmailRegistrationFixture {
    @Container @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18");
    @Autowired JdbcClient jdbc;

    @Test
    void onlyConfirmationCreatesAnAccountAndLaterLoginOnlyNeedsThePassword() throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        String body = registration(email, "SEEKER");
        var session = new MockHttpSession();
        requestCode(body).andExpect(status().isAccepted()).andExpect(result -> assertThat(result.getResponse().getContentAsString()).isEmpty());
        mvc.perform(get("/api/v1/me").session(session)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        requestCode(body).andExpect(status().isTooManyRequests());
        String code = deliveredCode(email);
        confirm(session, body, code).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email));
        mvc.perform(get("/api/v1/me").session(session)).andExpect(status().isOk());
        confirm(new MockHttpSession(), body, code).andExpect(status().isConflict());
        mvc.perform(post("/api/v1/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
    }

    @Test
    void wrongGuessesPersistAndExpiredChallengesCannotCreateAccounts() throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        String body = registration(email, "EMPLOYER");
        var session = new MockHttpSession();
        requestCode(body).andExpect(status().isAccepted());
        String code = deliveredCode(email);
        String wrong = code.equals("000000") ? "000001" : "000000";
        for (int i = 0; i < 5; i++) confirm(session, body, wrong).andExpect(status().isBadRequest());
        confirm(session, body, code).andExpect(status().isTooManyRequests());
        jdbc.sql("update email_code set created_at = created_at - interval '2 minutes' where email = ?").param(email).update();
        requestCode(body).andExpect(status().isAccepted());
        String latest = deliveredCode(email);
        if (!latest.equals(code)) confirm(session, body, code).andExpect(status().isBadRequest());
        jdbc.sql("update email_code set expires_at = now() - interval '1 minute' where email = ?").param(email).update();
        confirm(session, body, latest).andExpect(status().isBadRequest());
    }

    @Test
    void deliveryFailureAllowsImmediateRetryAndAdminRegistrationIsRefused() throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        String body = registration(email, "EMPLOYER");
        requestCode(registration(email, "ADMIN")).andExpect(status().isBadRequest());
        doThrow(new MailSendException("offline")).doNothing().when(mail).send(any(MimeMessage.class));
        requestCode(body).andExpect(status().isServiceUnavailable());
        requestCode(body).andExpect(status().isAccepted());
        confirm(new MockHttpSession(), body, deliveredCode(email)).andExpect(status().isOk());
    }
}
