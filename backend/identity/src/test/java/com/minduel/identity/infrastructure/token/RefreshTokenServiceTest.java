package com.minduel.identity.infrastructure.token;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.identity.infrastructure.token.RefreshTokenService.GeneratedRefreshToken;
import java.util.Base64;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RefreshTokenServiceTest {

    private RefreshTokenService service;

    @BeforeEach
    void setUp() {
        byte[] key = new byte[32];
        for (int i = 0; i < key.length; i++) {
            key[i] = (byte) (i + 7);
        }
        service = new RefreshTokenService(key);
    }

    @Test
    void generates256BitOpaqueTokensAndKeyedHashesOnly() {
        GeneratedRefreshToken generated = service.generate();
        byte[] decoded = Base64.getUrlDecoder().decode(generated.token());
        assertEquals(32, decoded.length);
        assertEquals(32, generated.hash().length);
        assertTrue(service.matches(generated.token(), generated.hash()));
        assertFalse(service.matches(generated.token() + "x", generated.hash()));
        assertArrayEquals(service.hash(generated.token()), generated.hash());
        assertTrue(service.hashHexVersioned(generated.token()).startsWith("v1$hmac-sha256$"));
        // Hash is not the raw token
        assertFalse(new String(generated.hash()).contains(generated.token()));
    }

    @Test
    void successiveTokensAreUnique() {
        Set<String> tokens = new HashSet<>();
        for (int i = 0; i < 32; i++) {
            assertTrue(tokens.add(service.generate().token()));
        }
        assertEquals(32, tokens.size());
        assertNotEquals(service.generate().token(), service.generate().token());
    }

    @Test
    void rejectsShortKeyAndBlankToken() {
        assertThrows(IllegalArgumentException.class, () -> new RefreshTokenService(new byte[16]));
        assertThrows(IllegalArgumentException.class, () -> service.hash(" "));
    }
}
