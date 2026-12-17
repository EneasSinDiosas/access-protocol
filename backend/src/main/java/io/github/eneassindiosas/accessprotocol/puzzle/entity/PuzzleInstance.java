package io.github.eneassindiosas.accessprotocol.puzzle.entity;

import io.github.eneassindiosas.accessprotocol.campaign.entity.Campaign;
import io.github.eneassindiosas.accessprotocol.campaign.entity.CampaignPuzzle;
import io.github.eneassindiosas.accessprotocol.session.entity.GameSession;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Represents a generated puzzle phase associated with a game session.
 * Player-facing content and validation data are stored separately.
 */
@Entity
@Table(name = "puzzle_instances")
public class PuzzleInstance {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "game_session_id", nullable = false, updatable = false)
    private GameSession gameSession;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "campaign_id", nullable = false, updatable = false)
    private Campaign campaign;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "campaign_puzzle_id", nullable = false, updatable = false)
    private CampaignPuzzle campaignPuzzle;

    @Column(name = "phase_number", nullable = false, updatable = false)
    private int phaseNumber;

    /**
     * Identifies the generator implementation used to create this phase.
     */
    @Column(name = "generator_version", nullable = false, length = 40)
    private String generatorVersion;

    /**
     * Data used to construct the player-facing representation of the phase.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "puzzle_payload", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> puzzlePayload;

    /**
     * Internal validation data that must never be exposed to the client.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "validation_payload", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> validationPayload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PuzzleStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "solved_at")
    private @Nullable Instant solvedAt;

    protected PuzzleInstance() {
    }

    public PuzzleInstance(
            GameSession gameSession,
            CampaignPuzzle campaignPuzzle,
            int phaseNumber,
            String generatorVersion,
            Map<String, Object> puzzlePayload,
            Map<String, Object> validationPayload
    ) {
        this.gameSession = Objects.requireNonNull(gameSession);
        this.campaignPuzzle = Objects.requireNonNull(campaignPuzzle);
        this.campaign = gameSession.getCampaign();
        this.generatorVersion = Objects.requireNonNull(generatorVersion);

        UUID campaignId = campaign.getId();

        if (campaignId == null
                || !campaignId.equals(campaignPuzzle.getCampaign().getId())) {
            throw new IllegalArgumentException(
                    "The puzzle must belong to the session campaign."
            );
        }

        if (phaseNumber < 1
                || phaseNumber > campaignPuzzle.getPhaseCount()) {
            throw new IllegalArgumentException(
                    "Phase number is outside the configured range."
            );
        }

        this.phaseNumber = phaseNumber;

        this.puzzlePayload = new LinkedHashMap<>(
                Objects.requireNonNull(puzzlePayload)
        );

        this.validationPayload = new LinkedHashMap<>(
                Objects.requireNonNull(validationPayload)
        );

        this.status = PuzzleStatus.LOCKED;
        this.createdAt = Instant.now();
    }

    /**
     * Makes the phase available after progression requirements
     * have been verified by the game service.
     */
    public void unlock() {
        if (status != PuzzleStatus.LOCKED) {
            throw new IllegalStateException(
                    "Only locked phases can be unlocked."
            );
        }

        this.status = PuzzleStatus.AVAILABLE;
    }

    /**
     * Marks the phase as solved after successful server-side validation.
     */
    public void markSolved() {
        if (status != PuzzleStatus.AVAILABLE) {
            throw new IllegalStateException(
                    "Only available phases can be solved."
            );
        }

        this.status = PuzzleStatus.SOLVED;
        this.solvedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public GameSession getGameSession() {
        return gameSession;
    }

    public Campaign getCampaign() {
        return campaign;
    }

    public CampaignPuzzle getCampaignPuzzle() {
        return campaignPuzzle;
    }

    public int getPhaseNumber() {
        return phaseNumber;
    }

    public String getGeneratorVersion() {
        return generatorVersion;
    }

    public Map<String, Object> getPuzzlePayload() {
        return Collections.unmodifiableMap(puzzlePayload);
    }

    public Map<String, Object> getValidationPayload() {
        return Collections.unmodifiableMap(validationPayload);
    }

    public PuzzleStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public @Nullable Instant getSolvedAt() {
        return solvedAt;
    }
}