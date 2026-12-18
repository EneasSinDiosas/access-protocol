package io.github.eneassindiosas.accessprotocol.puzzle.engine;

import io.github.eneassindiosas.accessprotocol.session.entity.Difficulty;
import org.jspecify.annotations.NullMarked;

import java.util.Map;
import java.util.Objects;

/**
 * Defines the generation parameters for a puzzle phase,
 * allowing reproducible generation based on its seed.
 */
@NullMarked
public record PuzzleContext(
        long seed,
        Difficulty difficulty,
        int phaseNumber,
        Map<String, Object> configuration
) {

    public PuzzleContext {
        Objects.requireNonNull(difficulty, "Difficulty must not be null.");
        Objects.requireNonNull(configuration, "Configuration must not be null.");

        if (phaseNumber < 1) {
            throw new IllegalArgumentException(
                    "Phase number must be greater than zero."
            );
        }

        configuration = Map.copyOf(configuration);
    }
}