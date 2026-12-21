package io.github.eneassindiosas.accessprotocol.session.repository;

import io.github.eneassindiosas.accessprotocol.session.entity.GameSession;
import io.github.eneassindiosas.accessprotocol.session.entity.SessionStatus;
import jakarta.persistence.LockModeType;
import org.jspecify.annotations.NullMarked;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Provides session lookup and campaign-level session queries.
 */
@NullMarked
public interface GameSessionRepository
        extends JpaRepository<GameSession, UUID> {

    Optional<GameSession> findBySessionTokenHash(
            byte[] sessionTokenHash
    );

    List<GameSession> findAllByCampaign_IdAndStatus(
            UUID campaignId,
            SessionStatus status
    );

    List<GameSession> findAllByInvitation_Id(UUID invitationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<GameSession> findByIdAndInvitation_Id(
            UUID id,
            UUID invitationId
    );

    /**
     * Locks an authorized session while its progression is modified.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<GameSession> findByIdAndSessionTokenHash(
            UUID id,
            byte[] sessionTokenHash
    );
}