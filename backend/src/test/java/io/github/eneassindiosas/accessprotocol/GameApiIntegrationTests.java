package io.github.eneassindiosas.accessprotocol;

import io.github.eneassindiosas.accessprotocol.campaign.entity.Campaign;
import io.github.eneassindiosas.accessprotocol.campaign.entity.CampaignPuzzle;
import io.github.eneassindiosas.accessprotocol.campaign.entity.CampaignVisibility;
import io.github.eneassindiosas.accessprotocol.campaign.entity.GenerationMode;
import io.github.eneassindiosas.accessprotocol.campaign.repository.CampaignPuzzleRepository;
import io.github.eneassindiosas.accessprotocol.campaign.repository.CampaignRepository;
import io.github.eneassindiosas.accessprotocol.invitation.service.InvitationService;
import io.github.eneassindiosas.accessprotocol.puzzle.repository.PuzzleInstanceRepository;
import org.json.JSONObject;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
class GameApiIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CampaignRepository campaignRepository;

    @Autowired
    private CampaignPuzzleRepository campaignPuzzleRepository;

    @Autowired
    private InvitationService invitationService;

    @Autowired
    private PuzzleInstanceRepository puzzleInstanceRepository;

    @Test
    void shouldCompletePrivateCampaignThroughApi() throws Exception {
        var campaign = createCampaign(
                "Private API campaign",
                null,
                CampaignVisibility.PRIVATE
        );

        var invitation = invitationService.createInvitation(
                campaign.getId(), null
        );

        var invitationAuthorization = "Bearer " + invitation.token();

        var created = mockMvc.perform(
                        post("/api/sessions/private")
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        invitationAuthorization
                                )
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "difficulty": "NORMAL"
                                        }
                                        """)
                )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sessionId").exists())
                .andExpect(jsonPath("$.token").exists())
                .andReturn();

        var session = new JSONObject(
                created.getResponse().getContentAsString()
        );

        var sessionId = UUID.fromString(
                session.getString("sessionId")
        );

        var authorization = "Bearer " + session.getString("token");

        mockMvc.perform(
                        get("/api/sessions/private")
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        invitationAuthorization
                                )
                )
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$[0].sessionId")
                                .value(sessionId.toString())
                );

        mockMvc.perform(
                        post("/api/sessions/{id}/initialize", sessionId)
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        authorization
                                )
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPhases").value(3))
                .andExpect(jsonPath("$.completedPhases").value(0))
                .andExpect(jsonPath("$.activePhase").exists())
                .andExpect(
                        jsonPath("$.activePhase.validationPayload")
                                .doesNotExist()
                )
                .andExpect(jsonPath("$.rewards").isEmpty());

        var phases = puzzleInstanceRepository
                .findAllByGameSession_IdOrderByCampaignPuzzle_PositionAscPhaseNumberAsc(
                        sessionId
                );

        var firstId = phases.getFirst().getId();

        mockMvc.perform(
                        get(
                                "/api/sessions/{id}/puzzles/{phase}/hints/1",
                                sessionId,
                                firstId
                        ).header(
                                HttpHeaders.AUTHORIZATION,
                                authorization
                        )
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hint").isNotEmpty());

        for (int i = 0; i < phases.size(); i++) {
            var phase = phases.get(i);

            var answer = new JSONObject()
                    .put(
                            "presses",
                            Objects.requireNonNull(
                                    phase.getValidationPayload()
                                            .get("solutionPresses")
                            )
                    )
                    .toString();

            mockMvc.perform(
                            post(
                                    "/api/sessions/{id}/puzzles/{phase}/answers",
                                    sessionId,
                                    phase.getId()
                            )
                                    .header(
                                            HttpHeaders.AUTHORIZATION,
                                            authorization
                                    )
                                    .contentType(
                                            MediaType.APPLICATION_JSON
                                    )
                                    .content(answer)
                    )
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.correct").value(true))
                    .andExpect(
                            jsonPath("$.progress.completedPhases")
                                    .value(i + 1)
                    );
        }

        mockMvc.perform(
                        get("/api/sessions/{id}/progress", sessionId)
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        authorization
                                )
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.completedPhases").value(3))
                .andExpect(jsonPath("$.rewards.length()").value(1))
                .andExpect(jsonPath("$.rewards[0].digit").value(7));

        var resumed = mockMvc.perform(
                        post(
                                "/api/sessions/private/{id}/resume",
                                sessionId
                        ).header(
                                HttpHeaders.AUTHORIZATION,
                                invitationAuthorization
                        )
                )
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.sessionId")
                                .value(sessionId.toString())
                )
                .andReturn();

        var recovered = new JSONObject(
                resumed.getResponse().getContentAsString()
        );

        assertNotEquals(
                session.getString("token"),
                recovered.getString("token")
        );

        mockMvc.perform(
                        get("/api/sessions/{id}/progress", sessionId)
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        authorization
                                )
                )
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldExposeOnlyPublicCampaigns() throws Exception {
        createCampaign(
                "Public API campaign",
                "api-public-test",
                CampaignVisibility.PUBLIC
        );

        createCampaign(
                "Private API campaign",
                null,
                CampaignVisibility.PRIVATE
        );

        mockMvc.perform(get("/api/campaigns"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$[?(@.slug == 'api-public-test')]")
                                .isNotEmpty()
                )
                .andExpect(
                        jsonPath("$[?(@.name == 'Private API campaign')]")
                                .isEmpty()
                );

        mockMvc.perform(
                        post("/api/sessions/public")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "campaignSlug": "api-public-test",
                                            "playerAlias": "Test player",
                                            "difficulty": "NORMAL"
                                        }
                                        """)
                )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sessionId").exists())
                .andExpect(jsonPath("$.token").exists());
    }

    @Test
    void shouldRejectInvalidRequests() throws Exception {
        mockMvc.perform(
                        post("/api/sessions/public")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}")
                )
                .andExpect(status().isBadRequest());

        mockMvc.perform(
                        post("/api/sessions/private")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "difficulty": "NORMAL"
                                        }
                                        """)
                )
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        get(
                                "/api/sessions/{id}/progress",
                                UUID.randomUUID()
                        ).header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer invalid"
                        )
                )
                .andExpect(status().isForbidden());
    }

    private Campaign createCampaign(
            String name,
            @Nullable String slug,
            CampaignVisibility visibility
    ) {
        var campaign = new Campaign(
                name,
                slug,
                visibility,
                GenerationMode.PROCEDURAL,
                "terminal"
        );

        campaign.activate();
        campaignRepository.save(campaign);

        campaignPuzzleRepository.save(
                new CampaignPuzzle(
                        campaign,
                        "SYSTEM_OVERRIDE",
                        1,
                        3,
                        Map.of("rewardDigit", 7)
                )
        );

        return campaign;
    }
}