package io.github.eneassindiosas.accessprotocol.reward.entity;

import io.github.eneassindiosas.accessprotocol.campaign.entity.CampaignPuzzle;
import io.github.eneassindiosas.accessprotocol.puzzle.entity.PuzzleInstance;
import io.github.eneassindiosas.accessprotocol.puzzle.entity.PuzzleStatus;
import io.github.eneassindiosas.accessprotocol.session.entity.GameSession;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Represents a reward unlocked after completing all phases
 * of a campaign puzzle within a game session.
 */
@Entity
@Table(name = "rewards")
public class Reward {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "game_session_id", nullable = false, updatable = false)
    private GameSession gameSession;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "campaign_puzzle_id", nullable = false, updatable = false)
    private CampaignPuzzle campaignPuzzle;

    /**
     * References the final solved phase associated with the reward.
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "final_instance_id", nullable = false, updatable = false)
    private PuzzleInstance finalInstance;

    @Column(name = "reward_digit", nullable = false, updatable = false)
    private short rewardDigit;

    @Column(name = "unlocked_at", nullable = false, updatable = false)
    private Instant unlockedAt;

    /**
     * Creates a reward for a solved final phase.
     * The game service must verify that all preceding phases
     * have also been completed before issuing the reward.
     */
    public Reward(
            PuzzleInstance finalInstance,
            int rewardDigit
    ) {
        this.finalInstance = Objects.requireNonNull(finalInstance);
        this.gameSession = finalInstance.getGameSession();
        this.campaignPuzzle = finalInstance.getCampaignPuzzle();

        if (finalInstance.getStatus() != PuzzleStatus.SOLVED) {
            throw new IllegalArgumentException(
                    "Rewards require a solved puzzle phase."
            );
        }

        if (finalInstance.getPhaseNumber()
                != campaignPuzzle.getPhaseCount()) {
            throw new IllegalArgumentException(
                    "Rewards can only be associated with the final phase."
            );
        }

        if (rewardDigit < 0 || rewardDigit > 9) {
            throw new IllegalArgumentException(
                    "Reward digit must be between 0 and 9."
            );
        }

        this.rewardDigit = (short) rewardDigit;
        this.unlockedAt = Instant.now();
    }

    protected Reward() {
    }

    public UUID getId() {
        return id;
    }

    public GameSession getGameSession() {
        return gameSession;
    }

    public CampaignPuzzle getCampaignPuzzle() {
        return campaignPuzzle;
    }

    public PuzzleInstance getFinalInstance() {
        return finalInstance;
    }

    public short getRewardDigit() {
        return rewardDigit;
    }

    public Instant getUnlockedAt() {
        return unlockedAt;
    }
}