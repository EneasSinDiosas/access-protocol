package io.github.eneassindiosas.accessprotocol.puzzle.engine;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.Optional;

/**
 * Defines the contract for procedural puzzle generation,
 * solution validation and progressive hints.
 */
@NullMarked
public interface PuzzleEngine {

    String type();

    String version();

    GeneratedPuzzle generate(PuzzleContext context);

    boolean validate(
            Map<String, Object> puzzlePayload,
            Map<String, Object> validationPayload,
            @Nullable Map<String, @Nullable Object> answer
    );

    Optional<String> hint(
            Map<String, Object> puzzlePayload,
            Map<String, Object> validationPayload,
            int hintLevel
    );
}