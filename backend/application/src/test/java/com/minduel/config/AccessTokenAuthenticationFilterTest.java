package com.minduel.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.minduel.identity.domain.Account;
import com.minduel.identity.domain.AccountRepository;
import com.minduel.identity.domain.Session;
import com.minduel.identity.domain.SessionRepository;
import com.minduel.identity.infrastructure.token.AccessTokenService;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

class AccessTokenAuthenticationFilterTest {
    private static final Instant NOW = Instant.parse("2026-08-06T18:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final UUID ACCOUNT_ID = UUID.randomUUID();
    private static final UUID SESSION_ID = UUID.randomUUID();
    private final AccountRepository accounts = mock(AccountRepository.class);
    private final SessionRepository sessions = mock(SessionRepository.class);
    private final AccessTokenService tokens = new AccessTokenService(
            "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8),
            "minduel-local",
            "minduel-android",
            java.time.Duration.ofMinutes(5),
            CLOCK);

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void authenticatesOnlyWhenAccountAndSessionRemainAuthoritative() throws Exception {
        Session session = Session.issue(
                SESSION_ID,
                ACCOUNT_ID,
                UUID.randomUUID(),
                UUID.randomUUID(),
                new byte[] {1},
                NOW,
                NOW.plusSeconds(600));
        when(accounts.findById(ACCOUNT_ID)).thenReturn(Optional.of(Account.active(ACCOUNT_ID, NOW)));
        when(sessions.findById(SESSION_ID)).thenReturn(Optional.of(session));
        MockHttpServletRequest request = requestWithToken();

        new AccessTokenAuthenticationFilter(tokens, accounts, sessions, CLOCK)
                .doFilter(request, new MockHttpServletResponse(), (ignoredRequest, ignoredResponse) -> {});

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(request.getAttribute(AccessTokenAuthenticationFilter.PRINCIPAL_ATTRIBUTE))
                .isInstanceOf(AuthenticatedPrincipal.class);
    }

    @Test
    void rejectsSuspendedAccountAndRevokedSessionState() throws Exception {
        when(accounts.findById(ACCOUNT_ID))
                .thenReturn(Optional.of(Account.active(ACCOUNT_ID, NOW).suspend(NOW.plusSeconds(1))));
        when(sessions.findById(SESSION_ID))
                .thenReturn(Optional.of(Session.issue(
                        SESSION_ID,
                        ACCOUNT_ID,
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        new byte[] {1},
                        NOW,
                        NOW.plusSeconds(600))));

        new AccessTokenAuthenticationFilter(tokens, accounts, sessions, CLOCK)
                .doFilter(requestWithToken(), new MockHttpServletResponse(), (ignoredRequest, ignoredResponse) -> {});

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    private MockHttpServletRequest requestWithToken() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(
                HttpHeaders.AUTHORIZATION,
                "Bearer " + tokens.issue(ACCOUNT_ID, SESSION_ID, NOW).token());
        return request;
    }
}
