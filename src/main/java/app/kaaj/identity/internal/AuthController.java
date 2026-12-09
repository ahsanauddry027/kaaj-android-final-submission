package app.kaaj.identity.internal;

import app.kaaj.identity.CurrentUser;
import app.kaaj.identity.Role;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.CacheControl;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import java.util.List;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import java.io.IOException;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Sign-in endpoints. The controller handles the HTTP request and the session; the rules (who may sign up,
 * unique email, password hashing) are in {@link AuthService}.
 * <ul>
 *   <li>{@code GET /api/v1/auth/csrf} sets the {@code XSRF-TOKEN} cookie; the web app calls it first.</li>
 *   <li>{@code POST /api/v1/auth/login} checks email and password and starts a session.</li>
 *   <li>{@code POST /api/v1/auth/register} sends a code. {@code POST /api/v1/auth/verify-email}
 *       creates the account and starts its first session.</li>
 *   <li>{@code POST /api/v1/auth/logout} is handled by Spring Security (see {@code SecurityConfig}).</li>
 *   <li>{@code GET /api/v1/me}: the signed-in user.</li>
 * </ul>
 */
@RestController
class AuthController {

    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository contextRepository;
    private final AuthService auth;
    private final GoogleMobileTokens googleTokens;
    private final ObjectProvider<ClientRegistrationRepository> registrations;
    private final CurrentUser currentUser;

    AuthController(AuthenticationManager authenticationManager, SecurityContextRepository contextRepository,
                   AuthService auth, CurrentUser currentUser,
                   GoogleMobileTokens googleTokens, ObjectProvider<ClientRegistrationRepository> registrations) {
        this.authenticationManager = authenticationManager;
        this.contextRepository = contextRepository;
        this.auth = auth;
        this.googleTokens = googleTokens;
        this.registrations = registrations;
        this.currentUser = currentUser;
    }

    record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {
    }

    record RegisterRequest(@NotBlank @Email @Size(max = 200) String email,
                           @NotBlank @Size(min = 8, max = 100) String password,
                           @NotNull Role role) {
    }

    record VerifyEmailRequest(@NotNull @Valid RegisterRequest registration,
                              @NotBlank @Pattern(regexp = "[0-9]{6}") String code) {
    }

    record MeResponse(UUID id, String email, Role role, String locale) {
    }

    @GetMapping("/api/v1/auth/csrf")
    ResponseEntity<Void> csrf(CsrfToken token) {
        token.getToken(); // reading the deferred token makes Spring Security write the XSRF-TOKEN cookie
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/v1/auth/login")
    MeResponse login(@Valid @RequestBody LoginRequest body, HttpServletRequest request, HttpServletResponse response) {
        Authentication authentication = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(AppUser.normalise(body.email()), body.password()));
        startSession(authentication, request, response);
        return me(UUID.fromString(authentication.getName()));
    }

    @PostMapping("/api/v1/auth/register")
    ResponseEntity<Void> register(@Valid @RequestBody RegisterRequest body) {
        auth.requestCode(body.email(), body.role());
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/api/v1/auth/verify-email")
    MeResponse verify(@Valid @RequestBody VerifyEmailRequest verification, HttpServletRequest request,
                      HttpServletResponse response) {
        RegisterRequest body = verification.registration();
        AppUser user = auth.confirm(body.email(), body.password(), body.role(), verification.code());
        return login(new LoginRequest(user.getEmail(), body.password()), request, response);
    }

    record GoogleTokenRequest(@NotBlank @Size(max = 16384) String idToken, Role role) {}

    @PostMapping("/api/v1/auth/google/challenge")
    ResponseEntity<GoogleMobileTokens.Challenge> googleChallenge(HttpServletRequest req) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(googleTokens.begin(req.getSession()));
    }

    @PostMapping("/api/v1/auth/google/token")
    MeResponse googleToken(@Valid @RequestBody GoogleTokenRequest body, HttpServletRequest req, HttpServletResponse res) {
        return finishGoogle(googleTokens.verify(body.idToken(), req.getSession(false)), body.role(), req, res);
    }

    MeResponse finishGoogle(GoogleIdentity identity, Role role, HttpServletRequest req, HttpServletResponse res) {
        var user = auth.signInWithGoogle(identity, role);
        var principal = UsernamePasswordAuthenticationToken.authenticated(user.getId().toString(), null,
                List.of(new SimpleGrantedAuthority(user.getRole().authority())));
        startSession(principal, req, res);
        return new MeResponse(user.getId(), user.getEmail(), user.getRole(), user.getLocale());
    }

    @GetMapping("/api/v1/auth/google")
    void google(@RequestParam(required = false) Role role, HttpServletRequest req, HttpServletResponse res) throws IOException {
        if (registrations.getIfAvailable() == null) {
            res.sendRedirect("/login?error=auth.google.unavailable");
            return;
        }
        if (role == Role.ADMIN) {
            res.sendRedirect("/login?error=auth.google.choose-role");
            return;
        }
        req.getSession().setAttribute(GoogleLoginSuccessHandler.ROLE_ATTRIBUTE, role);
        res.sendRedirect("/oauth2/authorization/google");
    }

    @GetMapping("/api/v1/me")
    MeResponse me() {
        return me(currentUser.id());
    }

    private MeResponse me(UUID id) {
        AppUser user = auth.get(id);
        return new MeResponse(user.getId(), user.getEmail(), user.getRole(), user.getLocale());
    }

    /** Stores the signed-in user in a new session (a fresh session ID prevents session fixation). */
    private void startSession(Authentication authentication, HttpServletRequest request, HttpServletResponse response) {
        if (request.getSession(false) != null) {
            request.changeSessionId();
        }
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        contextRepository.saveContext(context, request, response);
    }
}
