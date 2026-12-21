package io.github.eneassindiosas.accessprotocol.puzzle.repository;

import io.github.eneassindiosas.accessprotocol.puzzle.entity.PuzzleInstance;
import io.github.eneassindiosas.accessprotocol.puzzle.entity.PuzzleStatus;
import org.jspecify.annotations.NullMarked;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Provides access to generated puzzle phases and session progression.
 */
@NullMarked
public interface PuzzleInstanceRepository
        extends JpaRepository<PuzzleInstance, UUID> {

    List<PuzzleInstance>
    findAllByGameSession_IdAndCampaignPuzzle_IdOrderByPhaseNumberAsc(
            UUID gameSessionId,
            UUID campaignPuzzleId
    );

    Optional<PuzzleInstance>
    findByGameSession_IdAndCampaignPuzzle_IdAndPhaseNumber(
            UUID gameSessionId,
            UUID campaignPuzzleId,
            int phaseNumber
    );

    List<PuzzleInstance> findAllByGameSession_IdAndStatus(
            UUID gameSessionId,
            PuzzleStatus status
    );

    List<PuzzleInstance>
    findAllByGameSession_IdOrderByCampaignPuzzle_PositionAscPhaseNumberAsc(
            UUID gameSessionId
    );
}