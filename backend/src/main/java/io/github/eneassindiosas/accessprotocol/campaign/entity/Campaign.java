package io.github.eneassindiosas.accessprotocol.campaign.entity;

import jakarta.persistence.*;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Represents a playable campaign within Access Protocol.
 *
 * A campaign defines its visibility, puzzle generation strategy,
 * visual theme and availability.
 *
 * Public campaigns are identified by a unique slug, while private
 * campaigns require invitation-based access.
 *
 * The database schema is managed by Flyway. This entity maps
 * the existing campaigns table.
 */
@Entity
@Table(name = "campaigns")
public class Campaign {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 100)
    private String name;

    /**
     * Unique public identifier used in campaign URLs.
     * Must remain null for private campaigns.
     */
    @Column(unique = true, length = 80)
    private @Nullable String slug;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CampaignVisibility visibility;

    @Enumerated(EnumType.STRING)
    @Column(name = "generation_mode", nullable = false, length = 20)
    private GenerationMode generationMode;

    /**
     * Identifies the visual theme associated with the campaign.
     * Presentation details are handled separately by the frontend.
     */
    @Column(name = "theme_key", nullable = false, length = 50)
    private String themeKey;

    /**
     * New campaigns remain inactive until explicitly activated.
     */
    @Column(nullable = false)
    private boolean active = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /**
     * Required by JPA to instantiate the entity.
     */
    protected Campaign() {
    }

    /**
     * Creates an inactive campaign with the specified configuration.
     *
     * @param name displayed campaign name
     * @param slug unique public identifier, or null for private campaigns
     * @param visibility campaign visibility
     * @param generationMode puzzle generation strategy
     * @param themeKey associated visual theme identifier
     * @throws IllegalArgumentException if the slug is incompatible
     *         with the campaign visibility
     * @throws NullPointerException if a required argument is null
     */
    public Campaign(
            String name,
            @Nullable String slug,
            CampaignVisibility visibility,
            GenerationMode generationMode,
            String themeKey
    ) {
        this.name = Objects.requireNonNull(name);
        this.visibility = Objects.requireNonNull(visibility);
        this.generationMode = Objects.requireNonNull(generationMode);
        this.themeKey = Objects.requireNonNull(themeKey);

        // Enforce campaign visibility rules before persistence.
        // Equivalent integrity constraints are defined in PostgreSQL.
        if (visibility == CampaignVisibility.PUBLIC
                && (slug == null || slug.isBlank())) {
            throw new IllegalArgumentException(
                    "Public campaigns must have a slug."
            );
        }

        if (visibility == CampaignVisibility.PRIVATE && slug != null) {
            throw new IllegalArgumentException(
                    "Private campaigns cannot have a public slug."
            );
        }

        this.slug = slug;
    }

    /**
     * Initializes the creation timestamp before the entity
     * is persisted for the first time.
     */
    @PrePersist
    private void prePersist() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    /**
     * Enables the campaign.
     * Access authorization and readiness checks are handled
     * by the application service layer.
     */
    public void activate() {
        this.active = true;
    }

    /**
     * Disables the campaign without deleting its configuration
     * or associated game data.
     */
    public void deactivate() {
        this.active = false;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public @Nullable String getSlug() {
        return slug;
    }

    public CampaignVisibility getVisibility() {
        return visibility;
    }

    public GenerationMode getGenerationMode() {
        return generationMode;
    }

    public String getThemeKey() {
        return themeKey;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}