package io.github.eneassindiosas.accessprotocol.security.token;

import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class OpaqueTokenServiceTests {

    private final OpaqueTokenService tokenService =
            new OpaqueTokenService();

    @Test
    void shouldGenerateValidUrlSafeToken() {
        String token = tokenService.generateToken();

        assertEquals(43, token.length());
        assertTrue(tokenService.isValidFormat(token));

        byte[] decodedToken = Base64.getUrlDecoder().decode(token);

        assertEquals(32, decodedToken.length);
    }

    @Test
    void shouldGenerateDifferentTokens() {
        String firstToken = tokenService.generateToken();
        String secondToken = tokenService.generateToken();

        assertNotEquals(firstToken, secondToken);
    }

    @Test
    void shouldProduceConsistentHash() {
        String token = tokenService.generateToken();

        byte[] firstHash = tokenService.hash(token);
        byte[] secondHash = tokenService.hash(token);

        assertEquals(32, firstHash.length);
        assertArrayEquals(firstHash, secondHash);
    }

    @Test
    void shouldRejectInvalidTokens() {
        assertFalse(tokenService.isValidFormat(null));
        assertFalse(tokenService.isValidFormat(""));
        assertFalse(tokenService.isValidFormat("invalid-token"));

        assertThrows(
                IllegalArgumentException.class,
                () -> tokenService.hash(null)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> tokenService.hash("invalid-token")
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> tokenService.hash("!".repeat(43))
        );
    }
}