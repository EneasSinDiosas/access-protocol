package io.github.eneassindiosas.accessprotocol.session.dto;

import io.github.eneassindiosas.accessprotocol.common.ImmutableJson;
import io.github.eneassindiosas.accessprotocol.session.entity.Difficulty;
import io.github.eneassindiosas.accessprotocol.session.entity.SessionStatus;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Player-facing session state without private validation data.
 */
@NullMarked
public record GameProgress(
        UUID sessionId,
        String campaignName,
        String themeKey,
        Difficulty difficulty,
        SessionStatus status,
        int completedPhases,
        int totalPhases,
        @Nullable ActivePhase activePhase,
        List<UnlockedReward> rewards
) {

    public GameProgress {
        rewards = List.copyOf(rewards);
    }

    public record ActivePhase(
            UUID instanceId,
            String puzzleType,
            int puzzlePosition,
            int phaseNumber,
            int phaseCount,
            long failedAttempts,
            int availableHintLevel,
            Map<String, Object> puzzlePayload
    ) {

        public ActivePhase {
            puzzlePayload = ImmutableJson.copyOf(puzzlePayload);
        }
    }

    public record UnlockedReward(
            int puzzlePosition,
            int digit
    ) {
    }
}