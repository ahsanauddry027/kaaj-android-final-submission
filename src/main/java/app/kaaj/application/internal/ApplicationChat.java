package app.kaaj.application.internal;

import app.kaaj.identity.CurrentUser;
import app.kaaj.identity.Role;
import app.kaaj.shared.CursorPage;
import app.kaaj.shared.KaajException;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ApplicationChat {
    record Message(UUID id, UUID senderId, String text, Instant sentAt) {}

    private final ApplicationMessages messages;
    private final ApplicationService applications;
    private final CurrentUser currentUser;

    ApplicationChat(ApplicationMessages messages, ApplicationService applications, CurrentUser currentUser) {
        this.messages = messages;
        this.applications = applications;
        this.currentUser = currentUser;
    }

    private void requireParticipant(UUID application, UUID user) {
        if (currentUser.has(Role.EMPLOYER)) {
            applications.ownApplication(user, application);
        } else if (currentUser.has(Role.SEEKER)) {
            if (applications.mineOne(user, application).getStatus() == ApplicationStatus.WITHDRAWN) {
                throw KaajException.notFound("application.not-found");
            }
        } else {
            throw KaajException.forbidden("error.forbidden");
        }
    }

    @Transactional(readOnly = true)
    public CursorPage<Message> history(UUID application, String cursor, int size) {
        requireParticipant(application, currentUser.id());
        return messages.history(application, cursor, size);
    }

    @Transactional
    public Message send(UUID application, UUID request, String body) {
        UUID sender = currentUser.id();
        // Order sends against a simultaneous withdrawal before checking the application status.
        messages.lockApplication(application);
        requireParticipant(application, sender);
        return messages.insert(application, sender, request, body.strip());
    }
}
