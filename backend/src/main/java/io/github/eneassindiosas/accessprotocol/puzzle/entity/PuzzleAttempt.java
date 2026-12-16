package io.github.eneassindiosas.accessprotocol.puzzle.entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Records the outcome of an individual puzzle attempt.
 * Attempts are retained for progression statistics and hint calculation.
 */
@Entity
@Table(name = "puzzle_attempts")
public class PuzzleAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "puzzle_instance_id", nullable = false, updatable = false)
    private PuzzleInstance puzzleInstance;

    @Column(nullable = false, updatable = false)
    private boolean correct;

    @Column(name = "attempted_at", nullable = false, updatable = false)
    private Instant attemptedAt;

    protected PuzzleAttempt() {
    }

    public PuzzleAttempt(
            PuzzleInstance puzzleInstance,
            boolean correct
    ) {
        this.puzzleInstance = Objects.requireNonNull(puzzleInstance);
        this.correct = correct;
        this.attemptedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public PuzzleInstance getPuzzleInstance() {
        return puzzleInstance;
    }

    public boolean isCorrect() {
        return correct;
    }

    public Instant getAttemptedAt() {
        return attemptedAt;
    }
}