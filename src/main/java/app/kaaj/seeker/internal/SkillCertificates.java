package app.kaaj.seeker.internal;

import app.kaaj.shared.FileKind;
import app.kaaj.shared.FileStore;
import app.kaaj.shared.KaajException;
import app.kaaj.shared.Taxonomy;
import app.kaaj.shared.Term;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class SkillCertificates {
    record Certificate(UUID id, String seekerName, Term skill, String status, String reason,
                       Instant submittedAt, Instant reviewedAt, String fileKey) {}

    private final CertificateRepository records;
    private final FileStore files;
    private final Taxonomy taxonomy;

    SkillCertificates(CertificateRepository records, FileStore files, Taxonomy taxonomy) {
        this.records = records;
        this.files = files;
        this.taxonomy = taxonomy;
    }

    List<Certificate> mine(UUID owner) {
        return records.mine(owner);
    }

    List<Certificate> pending() {
        return records.pending();
    }

    @Transactional
    public Certificate submit(UUID owner, UUID submission, UUID skill, byte[] image, String name) {
        // Serialize concurrent retries before writing an image to disk.
        var existing = records.lockSubmission(owner, submission);
        if (existing.isPresent()) return existing.get();
        if (taxonomy.skills(List.of(skill)).isEmpty()) throw KaajException.badRequest("seeker.skill.unknown");
        var file = files.store(FileKind.CERTIFICATE, image, name);
        files.replaceOnCommit(file.key(), null);
        return records.insert(owner, submission, skill, file.key());
    }

    enum Decision { APPROVE, REJECT }

    @Transactional
    public Certificate decide(UUID id, UUID reviewer, Decision decision, String reason) {
        String status = decision == Decision.APPROVE ? "APPROVED" : "REJECTED";
        String note = decision == Decision.REJECT && reason != null ? reason.strip() : null;
        if (decision == Decision.REJECT && (note == null || note.isBlank())) {
            throw KaajException.badRequest("certificate.reason-required");
        }
        Certificate before = records.lockForReview(id)
                .orElseThrow(() -> KaajException.notFound("certificate.missing"));
        if (!before.status().equals("PENDING")) {
            if (before.status().equals(status) && Objects.equals(before.reason(), note)) return before;
            throw KaajException.conflict("certificate.already-reviewed");
        }
        Certificate result = records.finishReview(id, reviewer, status, note);
        files.replaceOnCommit(null, before.fileKey());
        return result;
    }
}
