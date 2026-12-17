package io.github.eneassindiosas.accessprotocol.puzzle.engine;

import org.jspecify.annotations.NullMarked;

import java.util.Map;
import java.util.Objects;

/**
 * Separates player-facing puzzle data from server-side validation data.
 */
@NullMarked
public record GeneratedPuzzle(
        Map<String, Object> puzzlePayload,
        Map<String, Object> validationPayload
) {

    public GeneratedPuzzle {
        Objects.requireNonNull(puzzlePayload, "Puzzle payload must not be null.");
        Objects.requireNonNull(validationPayload, "Validation payload must not be null.");

        puzzlePayload = Map.copyOf(puzzlePayload);
        validationPayload = Map.copyOf(validationPayload);
    }

    @Override
    public String toString() {
        return "GeneratedPuzzle[payloads redacted]";
    }
}