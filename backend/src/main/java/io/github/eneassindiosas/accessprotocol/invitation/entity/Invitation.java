package io.github.eneassindiosas.accessprotocol.invitation.entity;

import io.github.eneassindiosas.accessprotocol.campaign.entity.Campaign;
import jakarta.persistence.*;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Represents a reusable, revocable invitation to a campaign,
 * with either temporary or permanent validity.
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

    /**
     * Null indicates a permanent invitation that remains valid
     * until explicitly revoked.
     */
    @Column(name = "expires_at")
    private @Nullable Instant expiresAt;

    @Column(name = "revoked_at")
    private @Nullable Instant revokedAt;

    protected Invitation() {
    }

    public Invitation(
            Campaign campaign,
            byte[] tokenHash,
            @Nullable Instant expiresAt
    ) {
        this.campaign = Objects.requireNonNull(campaign);
        this.createdAt = Instant.now();
        this.expiresAt = expiresAt;

        if (tokenHash == null || tokenHash.length != 32) {
            throw new IllegalArgumentException(
                    "Invitation token hash must contain exactly 32 bytes."
            );
        }

        if (expiresAt != null && !expiresAt.isAfter(createdAt)) {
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
                && (expiresAt == null || instant.isBefore(expiresAt));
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

    public @Nullable Instant getExpiresAt() {
        return expiresAt;
    }

    public @Nullable Instant getRevokedAt() {
        return revokedAt;
    }
}