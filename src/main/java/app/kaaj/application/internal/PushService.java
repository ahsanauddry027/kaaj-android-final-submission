package app.kaaj.application.internal;

import app.kaaj.shared.KaajException;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
class PushService {
    private static final Logger log = LoggerFactory.getLogger(PushService.class);
    private final PushDevices devices;
    private final FirebaseSender firebase;

    PushService(PushDevices devices, FirebaseSender firebase) {
        this.devices = devices;
        this.firebase = firebase;
    }

    void register(UUID owner, UUID expectedOwner, UUID device, String token) {
        if (!owner.equals(expectedOwner)) throw KaajException.forbidden("error.forbidden");
        if (!firebase.enabled()) throw new KaajException(HttpStatus.SERVICE_UNAVAILABLE, "push.unavailable");
        devices.register(owner, device, token);
    }

    void remove(UUID owner, UUID device) {
        devices.remove(owner, device);
    }

    @Scheduled(fixedDelayString = "${kaaj.push.dispatch-delay-ms:5000}", initialDelayString = "${kaaj.push.initial-delay-ms:5000}")
    void dispatch() {
        if (!firebase.enabled()) return;
        devices.expireOld();
        for (int i = 0; i < 20; i++) {
            var next = devices.claim();
            if (next.isEmpty()) return;
            var delivery = next.get();
            try {
                if (firebase.send(delivery)) devices.delivered(delivery);
                else devices.invalidToken(delivery);
            } catch (IOException | RestClientException ex) {
                // Provider error bodies may contain the device token.
                String reason = ex instanceof RestClientResponseException response
                        ? "HTTP " + response.getStatusCode().value() : ex.getClass().getSimpleName();
                log.warn("Push delivery deferred for event {} ({})", delivery.event(), reason);
                devices.retry(delivery);
            }
        }
    }
}
