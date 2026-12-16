package io.github.eneassindiosas.accessprotocol.invitation.service;

import io.github.eneassindiosas.accessprotocol.campaign.entity.Campaign;
import io.github.eneassindiosas.accessprotocol.campaign.entity.CampaignVisibility;
import io.github.eneassindiosas.accessprotocol.campaign.repository.CampaignRepository;
import io.github.eneassindiosas.accessprotocol.invitation.entity.Invitation;
import io.github.eneassindiosas.accessprotocol.invitation.repository.InvitationRepository;
import io.github.eneassindiosas.accessprotocol.security.token.OpaqueTokenService;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Manages the issuance, validation and revocation of reusable
 * invitations for private campaigns.
 */
@Service
public class InvitationService {

    private static final String INVALID_INVITATION =
            "The invitation is invalid or unavailable.";

    private final InvitationRepository invitationRepository;
    private final CampaignRepository campaignRepository;
    private final OpaqueTokenService tokenService;

    public InvitationService(
            InvitationRepository invitationRepository,
            CampaignRepository campaignRepository,
            OpaqueTokenService tokenService
    ) {
        this.invitationRepository = invitationRepository;
        this.campaignRepository = campaignRepository;
        this.tokenService = tokenService;
    }

    /**
     * Issues a reusable invitation for a private campaign.
     * This operation must only be invoked by an authorized administrator.
     */
    @Transactional
    public IssuedInvitation createInvitation(
            UUID campaignId,
            Instant expiresAt
    ) {
        Campaign campaign = campaignRepository.findById(campaignId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Campaign not found.")
                );

        if (campaign.getVisibility() != CampaignVisibility.PRIVATE) {
            throw new IllegalArgumentException(
                    "Invitations are only supported for private campaigns."
            );
        }

        String token = tokenService.generateToken();

        Invitation invitation = new Invitation(
                campaign,
                tokenService.hash(token),
                expiresAt
        );

        invitationRepository.save(invitation);

        return new IssuedInvitation(
                invitation.getId(),
                token,
                invitation.getExpiresAt()
        );
    }

    /**
     * Resolves a valid invitation without consuming it,
     * allowing multiple playthroughs of the same campaign.
     */
    @Transactional(readOnly = true)
    public Invitation resolveInvitation(String token) {
        if (!tokenService.isValidFormat(token)) {
            throw new AccessDeniedException(INVALID_INVITATION);
        }

        Invitation invitation = invitationRepository
                .findByTokenHash(tokenService.hash(token))
                .orElseThrow(() ->
                        new AccessDeniedException(INVALID_INVITATION)
                );

        Campaign campaign = invitation.getCampaign();

        if (!invitation.isUsableAt(Instant.now())
                || !campaign.isActive()
                || campaign.getVisibility() != CampaignVisibility.PRIVATE) {
            throw new AccessDeniedException(INVALID_INVITATION);
        }

        return invitation;
    }

    /**
     * Revokes future access through the specified invitation.
     * This operation must only be invoked by an authorized administrator.
     */
    @Transactional
    public void revokeInvitation(UUID invitationId) {
        Invitation invitation = invitationRepository
                .findById(invitationId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Invitation not found.")
                );

        invitation.revoke();
    }
}