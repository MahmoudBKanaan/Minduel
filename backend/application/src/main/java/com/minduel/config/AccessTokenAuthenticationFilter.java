package com.minduel.config;

import com.minduel.identity.infrastructure.token.AccessTokenService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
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
    private final AccessTokenService tokens;

    AccessTokenAuthenticationFilter(AccessTokenService tokens) {
        this.tokens = tokens;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authorization != null && authorization.startsWith("Bearer ")) {
            try {
                var claims = tokens.verify(
                        authorization.substring("Bearer ".length()).trim());
                var authentication = UsernamePasswordAuthenticationToken.authenticated(
                        claims.accountId().toString(),
                        claims.sessionId(),
                        List.of(new SimpleGrantedAuthority("ROLE_PARTICIPANT")));
                SecurityContextHolder.getContext().setAuthentication(authentication);
                request.setAttribute(ACCOUNT_ATTRIBUTE, claims.accountId());
                request.setAttribute(SESSION_ATTRIBUTE, claims.sessionId());
            } catch (AccessTokenService.TokenException exception) {
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(request, response);
    }
}
