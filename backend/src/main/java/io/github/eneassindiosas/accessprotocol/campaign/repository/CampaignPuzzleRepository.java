package io.github.eneassindiosas.accessprotocol.campaign.repository;

import io.github.eneassindiosas.accessprotocol.campaign.entity.CampaignPuzzle;
import org.springframework.data.jpa.repository.JpaRepository;
import org.jspecify.annotations.NullMarked;

import java.util.List;
import java.util.Optional;
import java.util.UUID;


/**
 * Provides access to the ordered puzzle definitions of a campaign.
 */
@NullMarked
public interface CampaignPuzzleRepository
        extends JpaRepository<CampaignPuzzle, UUID> {

    List<CampaignPuzzle> findAllByCampaign_IdOrderByPositionAsc(
            UUID campaignId
    );

    Optional<CampaignPuzzle> findByCampaign_IdAndPosition(
            UUID campaignId,
            int position
    );
}
