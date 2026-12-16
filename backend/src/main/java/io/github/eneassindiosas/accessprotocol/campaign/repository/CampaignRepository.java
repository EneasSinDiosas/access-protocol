package io.github.eneassindiosas.accessprotocol.campaign.repository;

import io.github.eneassindiosas.accessprotocol.campaign.entity.Campaign;
import io.github.eneassindiosas.accessprotocol.campaign.entity.CampaignVisibility;
import org.springframework.data.jpa.repository.JpaRepository;
import org.jspecify.annotations.NullMarked;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Provides persistence and discovery operations for campaigns.
 */
@NullMarked
public interface CampaignRepository extends JpaRepository<Campaign, UUID> {

    Optional<Campaign> findBySlugAndVisibilityAndActiveTrue(
            String slug,
            CampaignVisibility visibility
    );

    List<Campaign> findAllByVisibilityAndActiveTrueOrderByNameAsc(
            CampaignVisibility visibility
    );
}
