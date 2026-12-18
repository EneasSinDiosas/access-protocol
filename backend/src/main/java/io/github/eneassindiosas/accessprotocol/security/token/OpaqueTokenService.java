package io.github.eneassindiosas.accessprotocol.security.token;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.regex.Pattern;

/**
 * Generates opaque access credentials and derives the hashes
 * used for invitation and game session persistence.
 */
@Service
public class OpaqueTokenService {

    private static final int TOKEN_BYTES = 32;

    private static final Pattern TOKEN_PATTERN =
            Pattern.compile("[A-Za-z0-9_-]{43}");

    private final SecureRandom secureRandom = new SecureRandom();

    public String generateToken() {
        byte[] randomBytes = new byte[TOKEN_BYTES];

        secureRandom.nextBytes(randomBytes);

        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(randomBytes);
    }

    /**
     * Derives a SHA-256 hash from a token without retaining
     * the original credential.
     *
     * @throws IllegalArgumentException if the token format is invalid
     */
    public byte[] hash(String token) {
        if (!isValidFormat(token)) {
            throw new IllegalArgumentException("Invalid token format.");
        }

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            return digest.digest(
                    token.getBytes(StandardCharsets.US_ASCII)
            );

        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(
                    "SHA-256 algorithm is unavailable.",
                    exception
            );
        }
    }

    public boolean isValidFormat(@Nullable String token) {
        return token != null
                && TOKEN_PATTERN.matcher(token).matches();
    }
}