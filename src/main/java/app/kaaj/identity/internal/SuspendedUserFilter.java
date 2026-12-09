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
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Ends the session of a user who was suspended after signing in: their next request gets 403
 * {@code auth.suspended} and they are signed out. Added to the security chain in {@link SecurityConfig}
 * (not a component, so it doesn't run twice).
 */
class SuspendedUserFilter extends OncePerRequestFilter {

    private final UserStatusCache statuses;
    private final HandlerExceptionResolver problems;

    SuspendedUserFilter(UserStatusCache statuses, HandlerExceptionResolver problems) {
        this.statuses = statuses;
        this.problems = problems;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken)
                && isUserId(authentication.getName())
                && !statuses.isActive(UUID.fromString(authentication.getName()))) {
            SecurityContextHolder.clearContext();
            HttpSession session = request.getSession(false);
            if (session != null) {
                session.invalidate();
            }
            problems.resolveException(request, response, null, new DisabledException("auth.suspended"));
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
