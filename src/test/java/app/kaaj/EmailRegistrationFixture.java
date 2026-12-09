package app.kaaj;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.regex.Pattern;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@TestPropertySource(properties = {
        "spring.mail.username=sender@example.test",
        "kaaj.auth.code-secret=local-test-secret-for-email-verification-only"
})
abstract class EmailRegistrationFixture {
    @Autowired MockMvc mvc;
    @MockitoBean JavaMailSender mail;

    @BeforeEach
    void createRealMimeMessages() {
        var factory = new JavaMailSenderImpl();
        when(mail.createMimeMessage()).thenAnswer(invocation -> factory.createMimeMessage());
    }

    String registration(String email, String role) {
        return "{\"email\":\"%s\",\"password\":\"Secret@123\",\"role\":\"%s\"}".formatted(email, role);
    }

    ResultActions requestCode(String registration) throws Exception {
        return mvc.perform(post("/api/v1/auth/register").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(registration));
    }

    String deliveredCode(String email) throws Exception {
        var sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mail, atLeastOnce()).send(sent.capture());
        var message = sent.getValue();
        message.saveChanges();
        assertThat(((InternetAddress) message.getFrom()[0]).getAddress()).isEqualTo("sender@example.test");
        assertThat(((InternetAddress) message.getAllRecipients()[0]).getAddress()).isEqualTo(email);
        assertThat(message.isMimeType("multipart/alternative")).isTrue();
        var alternatives = (MimeMultipart) message.getContent();
        assertThat(alternatives.getCount()).isEqualTo(2);
        var plain = alternatives.getBodyPart(0);
        var html = alternatives.getBodyPart(1);
        assertThat(plain.isMimeType("text/plain")).isTrue();
        assertThat(html.isMimeType("text/html")).isTrue();
        var match = Pattern.compile("\\b[0-9]{6}\\b").matcher((String) plain.getContent());
        assertThat(match.find()).isTrue();
        String code = match.group();
        assertThat((String) html.getContent()).contains(">" + code + "<", "10 minutes", "যাচাই কোড").doesNotContain("{{code}}");
        assertThat(message.getSubject()).doesNotContain(code);
        return code;
    }

    ResultActions confirm(MockHttpSession session, String registration, String code) throws Exception {
        return mvc.perform(post("/api/v1/auth/verify-email").session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"registration\":%s,\"code\":\"%s\"}".formatted(registration, code)));
    }

    MockHttpSession signUp(String email, String role) throws Exception {
        var session = new MockHttpSession();
        String registration = registration(email, role);
        requestCode(registration).andExpect(status().isAccepted());
        confirm(session, registration, deliveredCode(email)).andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value(role));
        return session;
    }
}
