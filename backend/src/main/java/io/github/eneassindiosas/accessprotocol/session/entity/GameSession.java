package io.github.eneassindiosas.accessprotocol.session.entity;

import io.github.eneassindiosas.accessprotocol.campaign.entity.Campaign;
import io.github.eneassindiosas.accessprotocol.campaign.entity.CampaignVisibility;
import io.github.eneassindiosas.accessprotocol.invitation.entity.Invitation;
import jakarta.persistence.*;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Represents an individual playthrough of a campaign, preserving
 * its generation settings, lifecycle and access credentials.
 */
@Entity
@Table(name = "game_sessions")
public class GameSession {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "campaign_id", nullable = false, updatable = false)
    private Campaign campaign;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "invitation_id", updatable = false)
    private @Nullable Invitation invitation;

    @Column(
            name = "session_token_hash",
            nullable = false,
            unique = true,
            columnDefinition = "bytea"
    )
    private byte[] sessionTokenHash;

    @Column(name = "player_alias", length = 50)
    private @Nullable String playerAlias;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Difficulty difficulty;

    /**
     * Server-side seed used to reproduce procedural puzzle generation.
     */
    @Column(name = "generation_seed", nullable = false, updatable = false)
    private long generationSeed;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SessionStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "last_activity_at", nullable = false)
    private Instant lastActivityAt;

    /**
     * Defines the lifetime of the session credential,
     * not a time limit for solving puzzles.
     */
    @Column(name = "access_expires_at", nullable = false)
    private Instant accessExpiresAt;

    @Column(name = "completed_at")
    private @Nullable Instant completedAt;

    protected GameSession() {
    }

    public GameSession(
            Campaign campaign,
            @Nullable Invitation invitation,
            byte[] sessionTokenHash,
            @Nullable String playerAlias,
            Difficulty difficulty,
            long generationSeed,
            Instant accessExpiresAt
    ) {
        this.campaign = Objects.requireNonNull(campaign);
        this.difficulty = Objects.requireNonNull(difficulty);
        this.accessExpiresAt = Objects.requireNonNull(accessExpiresAt);

        if (campaign.getVisibility() == CampaignVisibility.PRIVATE
                && invitation == null) {
            throw new IllegalArgumentException(
                    "Private campaigns require an invitation."
            );
        }

        if (invitation != null
                && (campaign.getId() == null
                || !campaign.getId().equals(invitation.getCampaign().getId()))) {
            throw new IllegalArgumentException(
                    "The invitation must belong to the selected campaign."
            );
        }

        if (sessionTokenHash == null || sessionTokenHash.length != 32) {
            throw new IllegalArgumentException(
                    "Session token hash must contain exactly 32 bytes."
            );
        }

        if (playerAlias != null && playerAlias.length() > 50) {
            throw new IllegalArgumentException(
                    "Player alias cannot exceed 50 characters."
            );
        }

        this.createdAt = Instant.now();

        if (!accessExpiresAt.isAfter(createdAt)) {
            throw new IllegalArgumentException(
                    "Access expiration must be after creation date."
            );
        }

        this.invitation = invitation;
        this.sessionTokenHash = sessionTokenHash.clone();
        this.playerAlias = playerAlias;
        this.generationSeed = generationSeed;
        this.status = SessionStatus.IN_PROGRESS;
        this.lastActivityAt = createdAt;
    }

    public boolean hasExpiredAt(Instant instant) {
        return !Objects.requireNonNull(instant).isBefore(accessExpiresAt);
    }

    public void recordActivity() {
        this.lastActivityAt = Instant.now();
    }

    /**
     * Marks the session as completed after the game service
     * has verified all required puzzles.
     */
    public void complete() {
        requireInProgress();

        Instant now = Instant.now();

        this.status = SessionStatus.COMPLETED;
        this.completedAt = now;
        this.lastActivityAt = now;
    }

    public void abandon() {
        requireInProgress();

        this.status = SessionStatus.ABANDONED;
        recordActivity();
    }

    private void requireInProgress() {
        if (status != SessionStatus.IN_PROGRESS) {
            throw new IllegalStateException(
                    "Only sessions in progress can change their lifecycle state."
            );
        }
    }

    /**
     * Replaces the session credential without changing game progression.
     * The previous credential becomes invalid after persistence.
     */
    public void rotateAccessCredential(
            byte[] newTokenHash,
            Instant newAccessExpiresAt
    ) {
        if (status == SessionStatus.ABANDONED) {
            throw new IllegalStateException(
                    "Abandoned sessions cannot be recovered."
            );
        }

        if (newTokenHash == null || newTokenHash.length != 32) {
            throw new IllegalArgumentException(
                    "Session token hash must contain exactly 32 bytes."
            );
        }

        Objects.requireNonNull(newAccessExpiresAt);

        Instant now = Instant.now();

        if (!newAccessExpiresAt.isAfter(now)) {
            throw new IllegalArgumentException(
                    "The new expiration date must be in the future."
            );
        }

        this.sessionTokenHash = newTokenHash.clone();
        this.accessExpiresAt = newAccessExpiresAt;
        this.lastActivityAt = now;
    }

    public UUID getId() {
        return id;
    }

    public Campaign getCampaign() {
        return campaign;
    }

    public @Nullable Invitation getInvitation() {
        return invitation;
    }

    public @Nullable String getPlayerAlias() {
        return playerAlias;
    }

    public Difficulty getDifficulty() {
        return difficulty;
    }

    public long getGenerationSeed() {
        return generationSeed;
    }

    public SessionStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getLastActivityAt() {
        return lastActivityAt;
    }

    public Instant getAccessExpiresAt() {
        return accessExpiresAt;
    }

    public @Nullable Instant getCompletedAt() {
        return completedAt;
    }
}