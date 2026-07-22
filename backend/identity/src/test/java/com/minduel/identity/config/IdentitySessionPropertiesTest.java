package com.minduel.identity.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.identity.application.RefreshSessionUseCase;
import com.minduel.identity.infrastructure.token.AccessTokenService;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/**
 * Access-token max lifetime 10 minutes, refresh-session max lifetime 30 days, rotation on every
 * refresh — values only through typed production configuration (KB identity security).
 */
class IdentitySessionPropertiesTest {

    @Test
    void productionDefaultsMatchKbHardMaximaAndRequireRotation() {
        IdentitySessionProperties props = IdentitySessionProperties.productionDefaults();
        assertEquals(Duration.ofMinutes(10), props.accessTokenLifetime());
        assertEquals(Duration.ofDays(30), props.refreshSessionLifetime());
        assertTrue(props.rotateRefreshOnEveryRefresh());
        assertEquals(Duration.ofMinutes(10), IdentitySessionProperties.ACCESS_TOKEN_MAX_LIFETIME);
        assertEquals(Duration.ofDays(30), IdentitySessionProperties.REFRESH_SESSION_MAX_LIFETIME);
        assertEquals(AccessTokenService.MAX_TTL, props.accessTokenLifetime());
        assertEquals(RefreshSessionUseCase.DEFAULT_SESSION_TTL, props.refreshSessionLifetime());
        assertTrue(RefreshSessionUseCase.ROTATE_ON_EVERY_REFRESH);
    }

    @Test
    void rejectsAccessTokenAboveTenMinutes() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new IdentitySessionProperties(
                        Duration.ofMinutes(11), Duration.ofDays(30), true));
    }

    @Test
    void rejectsRefreshSessionAboveThirtyDays() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new IdentitySessionProperties(
                        Duration.ofMinutes(10), Duration.ofDays(31), true));
    }

    @Test
    void rejectsDisabledRotation() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new IdentitySessionProperties(
                        Duration.ofMinutes(10), Duration.ofDays(30), false));
    }

    @Test
    void acceptsShorterPositiveLifetimesWhenRotationEnabled() {
        IdentitySessionProperties props =
                new IdentitySessionProperties(Duration.ofMinutes(5), Duration.ofDays(7), true);
        assertEquals(Duration.ofMinutes(5), props.accessTokenLifetime());
        assertEquals(Duration.ofDays(7), props.refreshSessionLifetime());
        assertTrue(props.rotateRefreshOnEveryRefresh());
    }

    @Test
    void accessTokenServiceEnforcesSameMaximumAsTypedConfig() {
        assertEquals(Duration.ofMinutes(10), AccessTokenService.MAX_TTL);
        assertEquals(Duration.ofDays(30), RefreshSessionUseCase.DEFAULT_SESSION_TTL);
        assertThrows(
                IllegalArgumentException.class,
                () -> new AccessTokenService(
                        new byte[32],
                        AccessTokenService.DEFAULT_ISSUER,
                        AccessTokenService.DEFAULT_AUDIENCE,
                        Duration.ofMinutes(15),
                        java.time.Clock.systemUTC()));
    }
}
