package app.kaaj.identity.internal;

import app.kaaj.identity.Role;
import app.kaaj.shared.KaajException;
import java.time.Clock;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sign-up and the signed-in user's details: the rules behind {@link AuthController}, which only deals with the
 * HTTP request and the session.
 */
@Service
class AuthService {

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AuthProperties authProperties;
    private final Clock clock;
    private final RegistrationCodes codes;

    AuthService(AppUserRepository users, PasswordEncoder passwordEncoder, AuthProperties authProperties, Clock clock, RegistrationCodes codes) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.authProperties = authProperties;
        this.clock = clock;
        this.codes = codes;
    }

    @Transactional
    void requestCode(String email, Role role) {
        codes.send(availableAddress(email, role));
    }

    // A rejected guess must still consume an attempt. Successful verification and creation commit together.
    @Transactional(noRollbackFor = KaajException.class)
    AppUser confirm(String email, String password, Role role, String code) {
        String address = availableAddress(email, role);
        codes.consume(address, code);
        return users.saveAndFlush(AppUser.withPassword(address, passwordEncoder.encode(password), role, clock.instant()));
    }

    @Transactional
    AppUser signInWithGoogle(GoogleIdentity identity, Role chosenRole) {
        if (identity.sub() == null || identity.sub().isBlank() || identity.email() == null || identity.email().isBlank()
                || !identity.verified()) throw KaajException.badRequest("auth.google.email-not-verified");
        if (chosenRole == Role.ADMIN) throw KaajException.badRequest("auth.google.choose-role");
        String email = AppUser.normalise(identity.email());
        codes.lockAddress("google-sub:" + identity.sub());
        codes.lockAddress(email);
        var linked = users.findByGoogleSub(identity.sub());
        if (linked.isPresent()) {
            var user = linked.get();
            if (user.getStatus() != AppUser.Status.ACTIVE) throw KaajException.forbidden("auth.suspended");
            return user;
        }
        if (!identity.authoritativeEmail()) throw KaajException.forbidden("auth.google.link");
        var user = users.findByEmail(email).orElse(null);
        if (user != null) {
            if (user.getStatus() != AppUser.Status.ACTIVE) throw KaajException.forbidden("auth.suspended");
            if (user.getGoogleSub() != null || user.getRole() == Role.ADMIN) throw KaajException.forbidden("auth.google.link");
        }
        if (user == null || !user.isEmailVerified()) {
            if (chosenRole == null) throw KaajException.badRequest("auth.google.choose-role");
            if (!authProperties.simpleSignUp()) throw KaajException.notFound("auth.sign-up-closed");
            if (user == null) {
                user = AppUser.withPassword(email, null, chosenRole, clock.instant());
            } else {
                user.replaceUnverifiedCredentials(chosenRole);
            }
        }
        user.linkGoogle(identity.sub());
        return users.save(user);
    }

    private String availableAddress(String email, Role role) {
        if (!authProperties.simpleSignUp()) {
            throw KaajException.notFound("auth.sign-up-closed");
        }
        if (role == Role.ADMIN) {
            throw KaajException.badRequest("auth.role-not-allowed");
        }
        String normalised = AppUser.normalise(email);
        codes.lockAddress(normalised);
        if (users.existsByEmail(normalised)) {
            throw KaajException.conflict("auth.email-taken");
        }
        return normalised;
    }

    @Transactional(readOnly = true)
    AppUser get(UUID id) {
        return users.findById(id).orElseThrow(() -> KaajException.notFound("auth.user-not-found"));
    }
}
