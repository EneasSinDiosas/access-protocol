package io.github.eneassindiosas.accessprotocol.session.service;

import org.jspecify.annotations.NonNull;

import java.time.Instant;
import java.util.UUID;

/**
 * Contains the access credential issued for a newly created game session.
 */
public record IssuedGameSession(
        UUID sessionId,
        String token,
        Instant accessExpiresAt
) {

    @Override
    public @NonNull String toString() {
        return "IssuedGameSession[sessionId=" + sessionId
                + ", token=REDACTED"
                + ", accessExpiresAt=" + accessExpiresAt + "]";
    }
}