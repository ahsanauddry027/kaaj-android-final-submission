package app.kaaj.identity.internal;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.util.UUID;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Invalidates the session on the next request after account deletion (401) or suspension (403).
 */
class SuspendedUserFilter extends OncePerRequestFilter {

    private final AppUserRepository users;
    private final HandlerExceptionResolver problems;

    SuspendedUserFilter(AppUserRepository users, HandlerExceptionResolver problems) {
        this.users = users;
        this.problems = problems;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken)
                && isUserId(authentication.getName())) {
            var status = users.sessionStatus(UUID.fromString(authentication.getName()));
            if (status.orElse(null) == AppUser.Status.ACTIVE) {
                chain.doFilter(request, response);
                return;
            }
            SecurityContextHolder.clearContext();
            HttpSession session = request.getSession(false);
            if (session != null) {
                session.invalidate();
            }
            problems.resolveException(request, response, null, status.isEmpty()
                    ? new AuthenticationCredentialsNotFoundException("Account deleted") : new DisabledException("auth.suspended"));
            return;
        }
        chain.doFilter(request, response);
    }

    private static boolean isUserId(String name) {
        try {
            UUID.fromString(name);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
