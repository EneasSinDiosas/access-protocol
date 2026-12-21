package io.github.eneassindiosas.accessprotocol.api;

import io.github.eneassindiosas.accessprotocol.campaign.dto.PublicCampaignSummary;
import io.github.eneassindiosas.accessprotocol.campaign.service.CampaignService;
import io.github.eneassindiosas.accessprotocol.session.dto.GameProgress;
import io.github.eneassindiosas.accessprotocol.session.dto.PrivateSessionSummary;
import io.github.eneassindiosas.accessprotocol.session.dto.PuzzleSubmissionResult;
import io.github.eneassindiosas.accessprotocol.session.entity.Difficulty;
import io.github.eneassindiosas.accessprotocol.session.service.GameProgressionService;
import io.github.eneassindiosas.accessprotocol.session.service.GameSessionService;
import io.github.eneassindiosas.accessprotocol.session.service.IssuedGameSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Exposes campaign discovery, session management and gameplay operations.
 */
@RestController
@RequestMapping("/api")
@NullMarked
public class GameController {

    private final CampaignService campaignService;
    private final GameSessionService sessionService;
    private final GameProgressionService progressionService;

    public GameController(
            CampaignService campaignService,
            GameSessionService sessionService,
            GameProgressionService progressionService
    ) {
        this.campaignService = campaignService;
        this.sessionService = sessionService;
        this.progressionService = progressionService;
    }

    @GetMapping("/campaigns")
    public List<PublicCampaignSummary> listCampaigns() {
        return campaignService.listPublicCampaigns();
    }

    @PostMapping(
            value = "/sessions/public",
            consumes = MediaType.APPLICATION_JSON_VALUE
    )
    public ResponseEntity<IssuedGameSession> startPublicSession(
            @Valid @RequestBody PublicSessionRequest request
    ) {
        IssuedGameSession session = sessionService.startPublicSession(
                request.campaignSlug(),
                request.playerAlias(),
                request.difficulty()
        );

        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(session);
    }

    @PostMapping(
            value = "/sessions/private",
            consumes = MediaType.APPLICATION_JSON_VALUE
    )
    public ResponseEntity<IssuedGameSession> startPrivateSession(
            @RequestHeader(
                    name = HttpHeaders.AUTHORIZATION,
                    required = false
            ) @Nullable String authorization,
            @Valid @RequestBody PrivateSessionRequest request
    ) {
        IssuedGameSession session = sessionService.startPrivateSession(
                bearerToken(authorization),
                request.playerAlias(),
                request.difficulty()
        );

        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(session);
    }

    @GetMapping("/sessions/private")
    public List<PrivateSessionSummary> listPrivateSessions(
            @RequestHeader(
                    name = HttpHeaders.AUTHORIZATION,
                    required = false
            ) @Nullable String authorization
    ) {
        return sessionService.listPrivateSessions(
                bearerToken(authorization)
        );
    }

    @PostMapping("/sessions/private/{sessionId}/resume")
    public ResponseEntity<IssuedGameSession> resumePrivateSession(
            @PathVariable("sessionId") UUID sessionId,
            @RequestHeader(
                    name = HttpHeaders.AUTHORIZATION,
                    required = false
            ) @Nullable String authorization
    ) {
        IssuedGameSession session = sessionService.resumePrivateSession(
                bearerToken(authorization),
                sessionId
        );

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(session);
    }

    @PostMapping("/sessions/{sessionId}/initialize")
    public GameProgress initialize(
            @PathVariable("sessionId") UUID sessionId,
            @RequestHeader(
                    name = HttpHeaders.AUTHORIZATION,
                    required = false
            ) @Nullable String authorization
    ) {
        return progressionService.initialize(
                sessionId,
                bearerToken(authorization)
        );
    }

    @GetMapping("/sessions/{sessionId}/progress")
    public GameProgress getProgress(
            @PathVariable("sessionId") UUID sessionId,
            @RequestHeader(
                    name = HttpHeaders.AUTHORIZATION,
                    required = false
            ) @Nullable String authorization
    ) {
        return progressionService.getProgress(
                sessionId,
                bearerToken(authorization)
        );
    }

    @PostMapping(
            value = "/sessions/{sessionId}/puzzles/{instanceId}/answers",
            consumes = MediaType.APPLICATION_JSON_VALUE
    )
    public PuzzleSubmissionResult submitAnswer(
            @PathVariable("sessionId") UUID sessionId,
            @PathVariable("instanceId") UUID instanceId,
            @RequestHeader(
                    name = HttpHeaders.AUTHORIZATION,
                    required = false
            ) @Nullable String authorization,
            @RequestBody Map<String, @Nullable Object> answer
    ) {
        return progressionService.submitAnswer(
                sessionId,
                bearerToken(authorization),
                instanceId,
                answer
        );
    }

    @GetMapping("/sessions/{sessionId}/puzzles/{instanceId}/hints/{level}")
    public ResponseEntity<Map<String, String>> getHint(
            @PathVariable("sessionId") UUID sessionId,
            @PathVariable("instanceId") UUID instanceId,
            @PathVariable("level") int level,
            @RequestHeader(
                    name = HttpHeaders.AUTHORIZATION,
                    required = false
            ) @Nullable String authorization
    ) {
        var hint = progressionService.getHint(
                sessionId,
                bearerToken(authorization),
                instanceId,
                level
        );

        return hint.map(value -> ResponseEntity.ok(
                        Map.of("hint", value)
                ))
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    private String bearerToken(@Nullable String authorization) {
        if (authorization == null
                || !authorization.regionMatches(
                true, 0, "Bearer ", 0, 7
        )
                || authorization.length() <= 7) {
            throw new AccessDeniedException("Invalid access credential.");
        }

        return authorization.substring(7);
    }

    public record PublicSessionRequest(
            @NotBlank @Size(max = 80) String campaignSlug,
            @NotBlank @Size(max = 50) String playerAlias,
            @NotNull Difficulty difficulty
    ) {
    }

    public record PrivateSessionRequest(
            @Nullable @Size(max = 50) String playerAlias,
            @NotNull Difficulty difficulty
    ) {
    }
}