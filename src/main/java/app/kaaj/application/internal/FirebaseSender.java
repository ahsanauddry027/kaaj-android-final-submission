package app.kaaj.application.internal;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.auth.oauth2.ServiceAccountCredentials;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@Component
class FirebaseSender {
    private final String project;
    private final String keyFile;
    private final RestClient http;
    private final JsonMapper json;
    private GoogleCredentials credentials;

    FirebaseSender(@Value("${kaaj.push.project-id:}") String project,
                   @Value("${kaaj.push.credentials-file:}") String keyFile, JsonMapper json) {
        this.project = project.trim();
        this.keyFile = keyFile;
        this.json = json;
        var requests = new SimpleClientHttpRequestFactory();
        requests.setConnectTimeout(Duration.ofSeconds(5));
        requests.setReadTimeout(Duration.ofSeconds(10));
        http = RestClient.builder().baseUrl("https://fcm.googleapis.com").requestFactory(requests).build();
    }

    boolean enabled() {
        return !project.isBlank();
    }

    private synchronized String accessToken() throws IOException {
        if (credentials == null) {
            GoogleCredentials source;
            if (keyFile.isBlank()) {
                source = GoogleCredentials.getApplicationDefault();
            } else {
                try (var key = Files.newInputStream(Path.of(keyFile))) {
                    source = ServiceAccountCredentials.fromStream(key);
                }
            }
            credentials = source.createScoped(List.of("https://www.googleapis.com/auth/firebase.messaging"));
        }
        credentials.refreshIfExpired();
        return credentials.getAccessToken().getTokenValue();
    }

    /** Returns false only when FCM reports that this registration token is permanently unregistered. */
    boolean send(PushDevices.Delivery delivery) throws IOException {
        Map<String, String> data = Map.of("device", delivery.device().toString(), "event", delivery.event().toString(),
                "seeker", delivery.seeker().toString(), "application", delivery.application().toString(), "status", delivery.status());
        String bearer = accessToken();
        try {
            http.post().uri("/v1/projects/{project}/messages:send", project)
                    .headers(headers -> headers.setBearerAuth(bearer))
                    .body(Map.of("message", Map.of("token", delivery.token(), "data", data,
                            "android", Map.of("priority", "high", "ttl", "86400s"))))
                    .retrieve().toBodilessEntity();
            return true;
        } catch (RestClientResponseException ex) {
            if (isUnregistered(ex)) return false;
            throw ex;
        }
    }

    boolean isUnregistered(RestClientResponseException response) {
        if (response.getStatusCode().value() != 404) return false;
        try {
            var body = json.readTree(response.getResponseBodyAsByteArray());
            if (body == null) return false;
            for (var detail : body.path("error").path("details")) {
                if ("type.googleapis.com/google.firebase.fcm.v1.FcmError".equals(detail.path("@type").asString())
                        && "UNREGISTERED".equals(detail.path("errorCode").asString())) return true;
            }
        } catch (JacksonException ignored) {
            // An empty or non-JSON error from a proxy is not evidence that the device token expired.
        }
        return false;
    }
}
