package app.kaaj.seeker.internal;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

interface SeekerProfileRepository extends JpaRepository<SeekerProfile, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<SeekerProfile> findForUpdateByUserId(UUID userId);

    boolean existsByUserIdAndPhotoKey(UUID userId, String photoKey);
}
