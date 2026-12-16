package io.github.eneassindiosas.accessprotocol.invitation.entity;

import io.github.eneassindiosas.accessprotocol.campaign.entity.Campaign;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Represents a time-limited, revocable invitation to a campaign.
 * Only the token hash is persisted, never the original token.
 */
@Entity
@Table(name = "invitations")
public class Invitation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "campaign_id", nullable = false, updatable = false)
    private Campaign campaign;

    @Column(
            name = "token_hash",
            nullable = false,
            unique = true,
            updatable = false,
            columnDefinition = "bytea"
    )
    private byte[] tokenHash;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected Invitation() {
    }

    public Invitation(
            Campaign campaign,
            byte[] tokenHash,
            Instant expiresAt
    ) {
        this.campaign = Objects.requireNonNull(campaign);
        this.createdAt = Instant.now();
        this.expiresAt = Objects.requireNonNull(expiresAt);

        if (tokenHash == null || tokenHash.length != 32) {
            throw new IllegalArgumentException(
                    "Invitation token hash must contain exactly 32 bytes."
            );
        }

        if (!expiresAt.isAfter(createdAt)) {
            throw new IllegalArgumentException(
                    "Expiration date must be after creation date."
            );
        }

        this.tokenHash = tokenHash.clone();
    }

    /**
     * Checks the invitation lifecycle independently of campaign
     * availability and other access authorization rules.
     */
    public boolean isUsableAt(Instant instant) {
        Objects.requireNonNull(instant);

        return revokedAt == null
                && !instant.isBefore(createdAt)
                && instant.isBefore(expiresAt);
    }

    /**
     * Revokes the invitation while preserving its historical record.
     * Subsequent revocation requests preserve the original timestamp.
     */
    public void revoke() {
        if (revokedAt == null) {
            revokedAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public Campaign getCampaign() {
        return campaign;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }
}