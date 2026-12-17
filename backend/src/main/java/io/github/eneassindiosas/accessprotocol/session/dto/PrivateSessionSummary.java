package io.github.eneassindiosas.accessprotocol.session.dto;

import io.github.eneassindiosas.accessprotocol.session.entity.Difficulty;
import io.github.eneassindiosas.accessprotocol.session.entity.SessionStatus;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.UUID;

/**
 * Session metadata available to the holder of its private invitation.
 */
public record PrivateSessionSummary(
        UUID sessionId,
        @Nullable String playerAlias,
        Difficulty difficulty,
        SessionStatus status,
        Instant lastActivityAt
) {
}