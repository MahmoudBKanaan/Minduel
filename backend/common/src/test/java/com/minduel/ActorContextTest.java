package com.minduel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.common.context.ActorContext;
import com.minduel.common.id.UuidV7;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ActorContextTest {

    @Test
    void authenticatedConstructorInvariants() {
        UUID accountId = UuidV7.newId();
        UUID sessionId = UuidV7.newId();
        UUID correlationId = UuidV7.newId();

        ActorContext ctx = ActorContext.authenticated(
                accountId, sessionId, Set.of("PARTICIPANT"), "EN", "v1", correlationId);

        assertTrue(ctx.isAuthenticated());
        assertEquals(accountId, ctx.accountId().orElseThrow());
        assertEquals(sessionId, ctx.sessionId().orElseThrow());
        assertEquals(Set.of("PARTICIPANT"), ctx.roles());
        assertEquals("en", ctx.language());
        assertEquals("v1", ctx.protocolVersion());
        assertEquals(correlationId, ctx.correlationId());
        assertEquals(accountId, ctx.requireAccountId());
        assertEquals(sessionId, ctx.requireSessionId());
    }

    @Test
    void authenticatedRejectsNullPrincipalAndSession() {
        UUID correlationId = UuidV7.newId();
        assertThrows(
                NullPointerException.class,
                () -> ActorContext.authenticated(
                        null, UuidV7.newId(), Set.of(), "en", "v1", correlationId));
        assertThrows(
                NullPointerException.class,
                () -> ActorContext.authenticated(
                        UuidV7.newId(), null, Set.of(), "en", "v1", correlationId));
        assertThrows(
                NullPointerException.class,
                () -> ActorContext.authenticated(
                        UuidV7.newId(), UuidV7.newId(), Set.of(), "en", "v1", null));
    }

    @Test
    void languageAndProtocolInvariants() {
        UUID accountId = UuidV7.newId();
        UUID sessionId = UuidV7.newId();
        UUID correlationId = UuidV7.newId();

        assertThrows(
                IllegalArgumentException.class,
                () -> ActorContext.authenticated(
                        accountId, sessionId, Set.of(), "fr", "v1", correlationId));
        assertThrows(
                IllegalArgumentException.class,
                () -> ActorContext.authenticated(
                        accountId, sessionId, Set.of(), "en", "", correlationId));
        assertThrows(
                IllegalArgumentException.class,
                () -> ActorContext.authenticated(
                        accountId, sessionId, Set.of(" "), "en", "v1", correlationId));
    }

    @Test
    void rolesAreImmutable() {
        ActorContext ctx = ActorContext.authenticated(
                UuidV7.newId(),
                UuidV7.newId(),
                Set.of("PARTICIPANT"),
                "ar",
                "webrtc-v1",
                UuidV7.newId());
        assertThrows(UnsupportedOperationException.class, () -> ctx.roles().add("ADMIN"));
    }

    @Test
    void authenticatedRoutesRequireNonNullPrincipal() {
        ActorContext anonymous = ActorContext.anonymous("en", "v1", UuidV7.newId());
        assertFalse(anonymous.isAuthenticated());
        assertTrue(anonymous.accountId().isEmpty());
        assertThrows(IllegalStateException.class, anonymous::requireAccountId);
        assertThrows(IllegalStateException.class, anonymous::requireSessionId);
    }

    @Test
    void anonymousAllowsPublicRoutesWithoutPrincipal() {
        UUID correlationId = UuidV7.newId();
        ActorContext ctx = ActorContext.anonymous("ar", "v1", correlationId);
        assertEquals("ar", ctx.language());
        assertEquals(correlationId, ctx.correlationId());
        assertTrue(ctx.roles().isEmpty());
    }
}
