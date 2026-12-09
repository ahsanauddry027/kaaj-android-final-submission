package app.kaaj.seeker;

import app.kaaj.shared.Term;
import java.util.List;
import java.util.UUID;

/** Skills backed by an approved certificate. Supporting images are private. */
public interface CertifiedSkills {
    List<Term> approvedSkills(UUID seekerId);
}
