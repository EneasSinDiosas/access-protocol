-- Private campaign invitations
CREATE TABLE invitations (
                             id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                             campaign_id UUID NOT NULL REFERENCES campaigns(id),
                             token_hash BYTEA NOT NULL UNIQUE,
                             created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                             expires_at TIMESTAMPTZ NOT NULL,
                             revoked_at TIMESTAMPTZ,

                             CONSTRAINT uq_invitation_campaign
                                 UNIQUE (id, campaign_id),

                             CONSTRAINT chk_invitation_token_hash
                                 CHECK (octet_length(token_hash) = 32),

                             CONSTRAINT chk_invitation_expiration
                                 CHECK (expires_at > created_at)
);


-- Individual game sessions
CREATE TABLE game_sessions (
                               id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                               campaign_id UUID NOT NULL REFERENCES campaigns(id),
                               invitation_id UUID,
                               session_token_hash BYTEA NOT NULL UNIQUE,
                               player_alias VARCHAR(50),
                               difficulty VARCHAR(20) NOT NULL DEFAULT 'NORMAL',
                               generation_seed BIGINT NOT NULL,
                               status VARCHAR(20) NOT NULL DEFAULT 'IN_PROGRESS',
                               created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                               last_activity_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                               access_expires_at TIMESTAMPTZ NOT NULL,
                               completed_at TIMESTAMPTZ,

                               CONSTRAINT fk_session_invitation_campaign
                                   FOREIGN KEY (invitation_id, campaign_id)
                                       REFERENCES invitations(id, campaign_id),

                               CONSTRAINT chk_session_token_hash
                                   CHECK (octet_length(session_token_hash) = 32),

                               CONSTRAINT chk_session_difficulty
                                   CHECK (difficulty IN ('EASY', 'NORMAL', 'HARD')),

                               CONSTRAINT chk_session_status
                                   CHECK (status IN ('IN_PROGRESS', 'COMPLETED', 'ABANDONED')),

                               CONSTRAINT chk_session_access_expiration
                                   CHECK (access_expires_at > created_at)
);


-- Indexes
CREATE INDEX idx_invitations_campaign_id
    ON invitations(campaign_id);

CREATE INDEX idx_game_sessions_campaign_id
    ON game_sessions(campaign_id);

CREATE INDEX idx_game_sessions_invitation_id
    ON game_sessions(invitation_id);