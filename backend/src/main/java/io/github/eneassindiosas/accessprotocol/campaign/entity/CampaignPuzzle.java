package io.github.eneassindiosas.accessprotocol.campaign.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Defines a puzzle within a campaign, including its execution order,
 * number of phases and puzzle-specific configuration.
 */
@Entity
@Table(name = "campaign_puzzles")
public class CampaignPuzzle {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "campaign_id", nullable = false)
    private Campaign campaign;

    @Column(name = "puzzle_type", nullable = false, length = 50)
    private String puzzleType;

    @Column(nullable = false)
    private int position;

    @Column(name = "phase_count", nullable = false)
    private int phaseCount;

    /**
     * Puzzle-specific settings interpreted by the corresponding
     * puzzle engine. This configuration is intended for server-side use.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> configuration;

    protected CampaignPuzzle() {
    }

    public CampaignPuzzle(
            Campaign campaign,
            String puzzleType,
            int position,
            int phaseCount,
            Map<String, Object> configuration
    ) {
        this.campaign = Objects.requireNonNull(campaign);
        this.puzzleType = Objects.requireNonNull(puzzleType);

        if (position < 1) {
            throw new IllegalArgumentException(
                    "Puzzle position must be greater than zero."
            );
        }

        if (phaseCount < 1) {
            throw new IllegalArgumentException(
                    "Phase count must be greater than zero."
            );
        }

        this.position = position;
        this.phaseCount = phaseCount;
        this.configuration = new LinkedHashMap<>(
                Objects.requireNonNull(configuration)
        );
    }

    public UUID getId() {
        return id;
    }

    public Campaign getCampaign() {
        return campaign;
    }

    public String getPuzzleType() {
        return puzzleType;
    }

    public int getPosition() {
        return position;
    }

    public int getPhaseCount() {
        return phaseCount;
    }

    public Map<String, Object> getConfiguration() {
        return Collections.unmodifiableMap(configuration);
    }
}
