package app.kaaj.application.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import tools.jackson.databind.json.JsonMapper;

class FirebaseSenderTests {
    private final FirebaseSender sender = new FirebaseSender("test", "", new JsonMapper());

    @Test
    void retiresOnlyTokensExplicitlyUnregisteredByFcm() {
        String unregistered = """
                {"error":{"details":[{"@type":"type.googleapis.com/google.firebase.fcm.v1.FcmError",
                "errorCode":"UNREGISTERED"}]}}
                """;
        assertThat(unregistered(HttpStatus.NOT_FOUND, unregistered)).isTrue();
        assertThat(unregistered(HttpStatus.FORBIDDEN, unregistered)).isFalse();
        assertThat(unregistered(HttpStatus.NOT_FOUND, unregistered.replace("FcmError", "OtherError"))).isFalse();
        assertThat(unregistered(HttpStatus.NOT_FOUND, "{}")).isFalse();
        assertThat(unregistered(HttpStatus.NOT_FOUND, "")).isFalse();
        assertThat(unregistered(HttpStatus.NOT_FOUND, "<html>proxy unavailable</html>")).isFalse();
    }

    private boolean unregistered(HttpStatus status, String body) {
        return sender.isUnregistered(new HttpClientErrorException(status, "test", body.getBytes(StandardCharsets.UTF_8),
                StandardCharsets.UTF_8));
    }
}
