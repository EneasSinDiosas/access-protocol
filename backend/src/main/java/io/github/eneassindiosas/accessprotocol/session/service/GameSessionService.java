package io.github.eneassindiosas.accessprotocol.session.service;

import io.github.eneassindiosas.accessprotocol.campaign.entity.Campaign;
import io.github.eneassindiosas.accessprotocol.campaign.entity.CampaignVisibility;
import io.github.eneassindiosas.accessprotocol.campaign.service.CampaignService;
import io.github.eneassindiosas.accessprotocol.invitation.entity.Invitation;
import io.github.eneassindiosas.accessprotocol.invitation.service.InvitationService;
import io.github.eneassindiosas.accessprotocol.security.token.OpaqueTokenService;
import io.github.eneassindiosas.accessprotocol.session.dto.PrivateSessionSummary;
import io.github.eneassindiosas.accessprotocol.session.entity.Difficulty;
import io.github.eneassindiosas.accessprotocol.session.entity.GameSession;
import io.github.eneassindiosas.accessprotocol.session.entity.SessionStatus;
import io.github.eneassindiosas.accessprotocol.session.repository.GameSessionRepository;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Creates, authorizes and recovers game sessions for public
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
            @Nullable String playerAlias,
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
     * Authorizes read access to an existing session.
     * Completed sessions remain accessible for reward retrieval.
     */
    @Transactional(readOnly = true)
    public GameSession requireSession(
            @Nullable UUID sessionId,
            @Nullable String token
    ) {
        return requireAuthorizedSession(sessionId, token, false);
    }

    /**
     * Authorizes and locks a session for progression updates.
     * The caller must provide an active transaction.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public GameSession requireSessionForUpdate(
            @Nullable UUID sessionId,
            @Nullable String token
    ) {
        return requireAuthorizedSession(sessionId, token, true);
    }

    private GameSession requireAuthorizedSession(
            @Nullable UUID sessionId,
            @Nullable String token,
            boolean lockForUpdate
    ) {
        if (sessionId == null
                || token == null
                || !tokenService.isValidFormat(token)) {
            throw new AccessDeniedException(INVALID_SESSION);
        }

        byte[] tokenHash = tokenService.hash(token);

        GameSession session = (
                lockForUpdate
                        ? gameSessionRepository.findByIdAndSessionTokenHash(
                        sessionId,
                        tokenHash
                )
                        : gameSessionRepository.findBySessionTokenHash(
                        tokenHash
                )
        ).orElseThrow(() ->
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

    /**
     * Lists recoverable sessions associated with a valid invitation,
     * ordered by their most recent activity.
     */
    @Transactional(readOnly = true)
    public List<PrivateSessionSummary> listPrivateSessions(
            String invitationToken
    ) {
        Invitation invitation = invitationService.resolveInvitation(
                invitationToken
        );

        return gameSessionRepository
                .findAllByInvitation_Id(invitation.getId())
                .stream()
                .filter(session ->
                        session.getStatus() != SessionStatus.ABANDONED
                )
                .sorted(
                        Comparator.comparing(GameSession::getLastActivityAt)
                                .reversed()
                )
                .map(session -> new PrivateSessionSummary(
                        session.getId(),
                        session.getPlayerAlias(),
                        session.getDifficulty(),
                        session.getStatus(),
                        session.getLastActivityAt()
                ))
                .toList();
    }

    /**
     * Recovers a private session using its associated invitation,
     * rotating the session credential without resetting game progress.
     */
    @Transactional
    public IssuedGameSession resumePrivateSession(
            String invitationToken,
            UUID sessionId
    ) {
        Invitation invitation = invitationService.resolveInvitation(
                invitationToken
        );

        if (sessionId == null) {
            throw new AccessDeniedException(INVALID_SESSION);
        }

        GameSession session = gameSessionRepository
                .findByIdAndInvitation_Id(
                        sessionId,
                        invitation.getId()
                )
                .orElseThrow(() ->
                        new AccessDeniedException(INVALID_SESSION)
                );

        if (session.getStatus() == SessionStatus.ABANDONED) {
            throw new AccessDeniedException(INVALID_SESSION);
        }

        String newToken = tokenService.generateToken();

        session.rotateAccessCredential(
                tokenService.hash(newToken),
                Instant.now().plus(accessTtl)
        );

        return new IssuedGameSession(
                session.getId(),
                newToken,
                session.getAccessExpiresAt()
        );
    }

    private IssuedGameSession createSession(
            Campaign campaign,
            @Nullable Invitation invitation,
            @Nullable String playerAlias,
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

    private @Nullable String normalizeAlias(
            @Nullable String playerAlias
    ) {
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