package app.kaaj.identity.internal;

import app.kaaj.identity.Role;
import app.kaaj.shared.KaajException;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

@Component
class GoogleLoginSuccessHandler implements AuthenticationSuccessHandler {
    static final String ROLE_ATTRIBUTE = "kaaj.google.signupRole";
    private final AuthController auth;
    private final String loginUrl;

    GoogleLoginSuccessHandler(AuthController auth, @Value("${kaaj.web.login-url:/login}") String loginUrl) {
        this.auth = auth;
        this.loginUrl = loginUrl;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest req, HttpServletResponse res, Authentication authentication)
            throws IOException {
        var token = ((OidcUser) authentication.getPrincipal()).getIdToken();
        var identity = new GoogleIdentity(token.getSubject(), token.getEmail(), Boolean.TRUE.equals(token.getEmailVerified()),
                token.getClaimAsString("hd"));
        var session = req.getSession();
        Role role = (Role) session.getAttribute(ROLE_ATTRIBUTE);
        session.removeAttribute(ROLE_ATTRIBUTE);
        try {
            var account = auth.finishGoogle(identity, role, req, res);
            res.sendRedirect(switch (account.role()) { case SEEKER -> "/seeker"; case EMPLOYER -> "/employer"; case ADMIN -> "/admin/verification"; });
        } catch (KaajException e) {
            SecurityContextHolder.clearContext();
            session.invalidate();
            res.sendRedirect(loginUrl + "?error=" + e.code());
        } catch (RuntimeException e) {
            SecurityContextHolder.clearContext();
            session.invalidate();
            throw e;
        }
    }
}
