package com.minduel.config;

import com.minduel.identity.domain.AccountRepository;
import com.minduel.identity.domain.AccountStatus;
import com.minduel.identity.domain.SessionRepository;
import com.minduel.identity.infrastructure.token.AccessTokenService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** Verifies Minduel access tokens before protected REST or WebSocket handshakes. */
final class AccessTokenAuthenticationFilter extends OncePerRequestFilter {
    public static final String ACCOUNT_ATTRIBUTE = "minduel.authenticatedAccountId";
    public static final String SESSION_ATTRIBUTE = "minduel.authenticatedSessionId";
    public static final String PRINCIPAL_ATTRIBUTE = "minduel.authenticatedPrincipal";
    private final AccessTokenService tokens;
    private final AccountRepository accounts;
    private final SessionRepository sessions;
    private final Clock clock;

    AccessTokenAuthenticationFilter(
            AccessTokenService tokens, AccountRepository accounts, SessionRepository sessions, Clock clock) {
        this.tokens = tokens;
        this.accounts = accounts;
        this.sessions = sessions;
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authorization != null && authorization.startsWith("Bearer ")) {
            AccessTokenService.AccessTokenClaims claims;
            try {
                claims = tokens.verify(
                        authorization.substring("Bearer ".length()).trim());
            } catch (AccessTokenService.TokenException | IllegalArgumentException exception) {
                SecurityContextHolder.clearContext();
                chain.doFilter(request, response);
                return;
            }
            var account = accounts.findById(claims.accountId());
            var session = sessions.findById(claims.sessionId());
            if (account.isPresent()
                    && account.get().status() != AccountStatus.SUSPENDED
                    && account.get().status() != AccountStatus.BANNED
                    && account.get().status() != AccountStatus.DELETION_PENDING
                    && account.get().status() != AccountStatus.DELETED
                    && session.isPresent()
                    && session.get().isBoundToAccount(claims.accountId())
                    && session.get().isActive(clock.instant())) {
                AuthenticatedPrincipal principal = new AuthenticatedPrincipal(
                        claims.accountId(),
                        claims.sessionId(),
                        account.get().status(),
                        claims.issuedAt(),
                        claims.expiresAt());
                var authentication = UsernamePasswordAuthenticationToken.authenticated(
                        principal, claims.sessionId(), List.of(new SimpleGrantedAuthority("ROLE_PARTICIPANT")));
                SecurityContextHolder.getContext().setAuthentication(authentication);
                request.setAttribute(ACCOUNT_ATTRIBUTE, claims.accountId());
                request.setAttribute(SESSION_ATTRIBUTE, claims.sessionId());
                request.setAttribute(PRINCIPAL_ATTRIBUTE, principal);
            } else {
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(request, response);
    }
}
