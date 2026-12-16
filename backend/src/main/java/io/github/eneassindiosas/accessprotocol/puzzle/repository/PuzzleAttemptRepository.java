package io.github.eneassindiosas.accessprotocol.puzzle.repository;

import io.github.eneassindiosas.accessprotocol.puzzle.entity.PuzzleAttempt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.jspecify.annotations.NullMarked;

import java.util.List;
import java.util.UUID;

/**
 * Provides attempt history and statistics for individual puzzle phases.
 */
@NullMarked
public interface PuzzleAttemptRepository
        extends JpaRepository<PuzzleAttempt, UUID> {

    List<PuzzleAttempt> findAllByPuzzleInstance_IdOrderByAttemptedAtAsc(
            UUID puzzleInstanceId
    );

    long countByPuzzleInstance_Id(UUID puzzleInstanceId);

    long countByPuzzleInstance_IdAndCorrectFalse(UUID puzzleInstanceId);
}