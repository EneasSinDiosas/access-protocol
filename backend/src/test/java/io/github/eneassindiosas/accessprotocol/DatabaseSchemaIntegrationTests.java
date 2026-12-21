package io.github.eneassindiosas.accessprotocol;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
class DatabaseSchemaIntegrationTests {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void shouldCreateAllDatabaseTables() {

        List<String> expected = List.of(
                "campaign_puzzles",
                "campaigns",
                "flyway_schema_history",
                "game_sessions",
                "invitations",
                "puzzle_attempts",
                "puzzle_instances",
                "rewards"
        );

        List<String> actual = jdbc.queryForList("""
                SELECT table_name
                FROM information_schema.tables
                WHERE table_schema = 'public'
                ORDER BY table_name
                """, String.class);

        assertEquals(expected, actual);
    }

    @Test
    void shouldRejectPrivateCampaignWithPublicSlug() {

        assertThrows(DataIntegrityViolationException.class, () ->
                jdbc.update("""
                        INSERT INTO campaigns
                            (name, slug, visibility, generation_mode, theme_key)
                        VALUES
                            ('Test campaign', 'private-test',
                             'PRIVATE', 'PROCEDURAL', 'terminal')
                        """)
        );
    }

    @Test
    void shouldRejectFixedGenerationForPrivateCampaigns() {

        assertThrows(DataIntegrityViolationException.class, () ->
                jdbc.update("""
                        INSERT INTO campaigns
                            (name, visibility, generation_mode, theme_key)
                        VALUES
                            ('Test campaign', 'PRIVATE', 'FIXED', 'terminal')
                        """)
        );
    }

    @Test
    void shouldRejectDuplicatePuzzlePosition() {

        UUID campaignId = createCampaign();

        jdbc.update("""
                INSERT INTO campaign_puzzles
                    (campaign_id, puzzle_type, position)
                VALUES (?, 'TEST_PUZZLE', 1)
                """, campaignId);

        assertThrows(DataIntegrityViolationException.class, () ->
                jdbc.update("""
                        INSERT INTO campaign_puzzles
                            (campaign_id, puzzle_type, position)
                        VALUES (?, 'TEST_PUZZLE', 1)
                        """, campaignId)
        );
    }

    @Test
    void shouldRejectInvalidInvitationHashLength() {

        UUID campaignId = createCampaign();

        assertThrows(DataIntegrityViolationException.class, () ->
                jdbc.update("""
                        INSERT INTO invitations
                            (campaign_id, token_hash, expires_at)
                        VALUES (?, ?, CURRENT_TIMESTAMP + INTERVAL '1 day')
                        """, campaignId, new byte[8])
        );
    }

    @Test
    void shouldRejectInvitationFromAnotherCampaign() {

        UUID firstCampaignId = createCampaign();
        UUID secondCampaignId = createCampaign();

        UUID invitationId = jdbc.queryForObject("""
                INSERT INTO invitations
                    (campaign_id, token_hash, expires_at)
                VALUES (?, ?, CURRENT_TIMESTAMP + INTERVAL '1 day')
                RETURNING id
                """, UUID.class, firstCampaignId, new byte[32]);

        assertThrows(DataIntegrityViolationException.class, () ->
                jdbc.update("""
                        INSERT INTO game_sessions
                            (campaign_id, invitation_id, session_token_hash,
                             generation_seed, access_expires_at)
                        VALUES (?, ?, ?, 42,
                                CURRENT_TIMESTAMP + INTERVAL '1 day')
                        """, secondCampaignId, invitationId, new byte[32])
        );
    }

    private UUID createCampaign() {

        return jdbc.queryForObject("""
                INSERT INTO campaigns
                    (name, visibility, generation_mode, theme_key)
                VALUES ('Test campaign', 'PRIVATE', 'PROCEDURAL', 'terminal')
                RETURNING id
                """, UUID.class);
    }
}
