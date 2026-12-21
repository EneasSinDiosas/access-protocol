package io.github.eneassindiosas.accessprotocol.session.dto;

import org.jspecify.annotations.NullMarked;

/**
 * Outcome of a puzzle answer and the resulting game state.
 */
@NullMarked
public record PuzzleSubmissionResult(
        boolean correct,
        boolean alreadySolved,
        GameProgress progress
) {
}