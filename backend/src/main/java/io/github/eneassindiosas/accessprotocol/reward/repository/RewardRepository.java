package io.github.eneassindiosas.accessprotocol.reward.repository;

import io.github.eneassindiosas.accessprotocol.reward.entity.Reward;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Provides access to unlocked rewards in campaign progression order.
 */
public interface RewardRepository extends JpaRepository<Reward, UUID> {

    List<Reward> findAllByGameSession_IdOrderByCampaignPuzzle_PositionAsc(
            UUID gameSessionId
    );

    Optional<Reward> findByGameSession_IdAndCampaignPuzzle_Id(
            UUID gameSessionId,
            UUID campaignPuzzleId
    );
}