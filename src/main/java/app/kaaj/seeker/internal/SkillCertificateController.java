package app.kaaj.seeker.internal;

import app.kaaj.identity.CurrentUser;
import app.kaaj.seeker.internal.SkillCertificates.Certificate;
import app.kaaj.seeker.internal.SkillCertificates.Decision;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
class SkillCertificateController {
    private final SkillCertificates certificates;
    private final CurrentUser user;

    SkillCertificateController(SkillCertificates certificates, CurrentUser user) {
        this.certificates = certificates;
        this.user = user;
    }

    @GetMapping("/api/v1/me/certificates")
    List<Certificate> mine() {
        return certificates.mine(user.id());
    }

    @PostMapping(value = "/api/v1/me/certificates", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    Certificate submit(@RequestHeader("Idempotency-Key") UUID submission, @RequestParam UUID skillId,
                       @RequestParam MultipartFile file) throws IOException {
        return certificates.submit(user.id(), submission, skillId, file.getBytes(), file.getOriginalFilename());
    }

    @GetMapping("/api/v1/admin/certificates")
    List<Certificate> pending() {
        return certificates.pending();
    }

    record Review(@NotNull Decision decision, @Size(max = 500) String reason) {}

    @PostMapping("/api/v1/admin/certificates/{id}/review")
    Certificate review(@PathVariable UUID id, @Valid @RequestBody Review review) {
        return certificates.decide(id, user.id(), review.decision(), review.reason());
    }
}
