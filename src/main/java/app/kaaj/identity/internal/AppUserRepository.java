package app.kaaj.identity.internal;

import app.kaaj.identity.Role;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface AppUserRepository extends JpaRepository<AppUser, UUID> {

    Optional<AppUser> findByEmail(String email);

    Optional<AppUser> findByGoogleSub(String sub);

    boolean existsByEmail(String email);

    boolean existsByRole(Role role);

    @Query("select u.status from AppUser u where u.id = :id")
    Optional<AppUser.Status> sessionStatus(UUID id);
}
