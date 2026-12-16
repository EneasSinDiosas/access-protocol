package io.github.eneassindiosas.accessprotocol.session.service;

import io.github.eneassindiosas.accessprotocol.campaign.entity.Campaign;
import io.github.eneassindiosas.accessprotocol.campaign.entity.CampaignVisibility;
import io.github.eneassindiosas.accessprotocol.campaign.service.CampaignService;
import io.github.eneassindiosas.accessprotocol.invitation.entity.Invitation;
import io.github.eneassindiosas.accessprotocol.invitation.service.InvitationService;
import io.github.eneassindiosas.accessprotocol.security.token.OpaqueTokenService;
import io.github.eneassindiosas.accessprotocol.session.entity.Difficulty;
import io.github.eneassindiosas.accessprotocol.session.entity.GameSession;
import io.github.eneassindiosas.accessprotocol.session.entity.SessionStatus;
import io.github.eneassindiosas.accessprotocol.session.repository.GameSessionRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Creates and authorizes game sessions for both public
 * and invitation-based campaigns.
 */
@Service
public class GameSessionService {

    private static final String INVALID_SESSION =
            "The game session is invalid or unavailable.";

    private final GameSessionRepository gameSessionRepository;
    private final CampaignService campaignService;
    private final InvitationService invitationService;
    private final OpaqueTokenService tokenService;
    private final Duration accessTtl;

    private final SecureRandom seedGenerator = new SecureRandom();

    public GameSessionService(
            GameSessionRepository gameSessionRepository,
            CampaignService campaignService,
            InvitationService invitationService,
            OpaqueTokenService tokenService,
            @Value("${access-protocol.session.access-ttl-days:30}")
            long accessTtlDays
    ) {
        this.gameSessionRepository = gameSessionRepository;
        this.campaignService = campaignService;
        this.invitationService = invitationService;
        this.tokenService = tokenService;

        if (accessTtlDays < 1 || accessTtlDays > 365) {
            throw new IllegalArgumentException(
                    "Session access TTL must be between 1 and 365 days."
            );
        }

        this.accessTtl = Duration.ofDays(accessTtlDays);
    }

    @Transactional
    public IssuedGameSession startPublicSession(
            String campaignSlug,
            String playerAlias,
            Difficulty difficulty
    ) {
        Campaign campaign = campaignService.requirePublicCampaign(
                campaignSlug
        );

        String normalizedAlias = normalizeAlias(playerAlias);

        if (normalizedAlias == null) {
            throw new IllegalArgumentException(
                    "Public sessions require a player alias."
            );
        }

        return createSession(
                campaign,
                null,
                normalizedAlias,
                difficulty
        );
    }

    @Transactional
    public IssuedGameSession startPrivateSession(
            String invitationToken,
            String playerAlias,
            Difficulty difficulty
    ) {
        Invitation invitation = invitationService.resolveInvitation(
                invitationToken
        );

        return createSession(
                invitation.getCampaign(),
                invitation,
                normalizeAlias(playerAlias),
                difficulty
        );
    }

    /**
     * Authorizes access to an existing session without exposing
     * whether an unauthorized session exists.
     *
     * Completed sessions remain accessible for reward retrieval.
     */
    @Transactional(readOnly = true)
    public GameSession requireSession(
            UUID sessionId,
            String token
    ) {
        if (sessionId == null || !tokenService.isValidFormat(token)) {
            throw new AccessDeniedException(INVALID_SESSION);
        }

        GameSession session = gameSessionRepository
                .findBySessionTokenHash(tokenService.hash(token))
                .orElseThrow(() ->
                        new AccessDeniedException(INVALID_SESSION)
                );

        if (!sessionId.equals(session.getId())
                || session.hasExpiredAt(Instant.now())
                || !session.getCampaign().isActive()
                || session.getStatus() == SessionStatus.ABANDONED) {
            throw new AccessDeniedException(INVALID_SESSION);
        }

        if (session.getCampaign().getVisibility()
                == CampaignVisibility.PRIVATE) {

            Invitation invitation = session.getInvitation();

            if (invitation == null || invitation.getRevokedAt() != null) {
                throw new AccessDeniedException(INVALID_SESSION);
            }
        }

        return session;
    }

    private IssuedGameSession createSession(
            Campaign campaign,
            Invitation invitation,
            String playerAlias,
            Difficulty difficulty
    ) {
        if (difficulty == null) {
            throw new IllegalArgumentException(
                    "A difficulty must be selected."
            );
        }

        String token = tokenService.generateToken();

        GameSession session = new GameSession(
                campaign,
                invitation,
                tokenService.hash(token),
                playerAlias,
                difficulty,
                seedGenerator.nextLong(),
                Instant.now().plus(accessTtl)
        );

        gameSessionRepository.save(session);

        return new IssuedGameSession(
                session.getId(),
                token,
                session.getAccessExpiresAt()
        );
    }

    private String normalizeAlias(String playerAlias) {
        if (playerAlias == null || playerAlias.isBlank()) {
            return null;
        }

        String normalizedAlias = playerAlias.strip();

        if (normalizedAlias.length() > 50) {
            throw new IllegalArgumentException(
                    "Player alias cannot exceed 50 characters."
            );
        }

        return normalizedAlias;
    }
}