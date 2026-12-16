package io.github.eneassindiosas.accessprotocol.invitation.repository;

import io.github.eneassindiosas.accessprotocol.invitation.entity.Invitation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.jspecify.annotations.NullMarked;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Provides invitation lookup and campaign-level management operations.
 */
@NullMarked
public interface InvitationRepository
        extends JpaRepository<Invitation, UUID> {

    Optional<Invitation> findByTokenHash(byte[] tokenHash);

    List<Invitation> findAllByCampaign_Id(UUID campaignId);
}