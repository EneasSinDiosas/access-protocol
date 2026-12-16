-- Additional constraints for campaign consistency
ALTER TABLE campaign_puzzles
    ADD CONSTRAINT uq_campaign_puzzle_campaign
        UNIQUE (id, campaign_id);

ALTER TABLE game_sessions
    ADD CONSTRAINT uq_game_session_campaign
        UNIQUE (id, campaign_id);


-- Individual puzzle phases
CREATE TABLE puzzle_instances (
                                  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                  game_session_id UUID NOT NULL,
                                  campaign_id UUID NOT NULL,
                                  campaign_puzzle_id UUID NOT NULL,
                                  phase_number INTEGER NOT NULL,
                                  generator_version VARCHAR(40) NOT NULL,
                                  puzzle_payload JSONB NOT NULL,
                                  validation_payload JSONB NOT NULL,
                                  status VARCHAR(20) NOT NULL DEFAULT 'LOCKED',
                                  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                  solved_at TIMESTAMPTZ,

                                  CONSTRAINT fk_instance_session
                                      FOREIGN KEY (game_session_id, campaign_id)
                                          REFERENCES game_sessions(id, campaign_id),

                                  CONSTRAINT fk_instance_campaign_puzzle
                                      FOREIGN KEY (campaign_puzzle_id, campaign_id)
                                          REFERENCES campaign_puzzles(id, campaign_id),

                                  CONSTRAINT uq_puzzle_instance_phase
                                      UNIQUE (game_session_id, campaign_puzzle_id, phase_number),

                                  CONSTRAINT uq_puzzle_instance_context
                                      UNIQUE (id, game_session_id, campaign_puzzle_id),

                                  CONSTRAINT chk_instance_phase_number
                                      CHECK (phase_number > 0),

                                  CONSTRAINT chk_instance_status
                                      CHECK (status IN ('LOCKED', 'AVAILABLE', 'SOLVED')),

                                  CONSTRAINT chk_instance_solved_at
                                      CHECK (
                                          (status = 'SOLVED' AND solved_at IS NOT NULL)
                                              OR
                                          (status <> 'SOLVED' AND solved_at IS NULL)
                                          ),

                                  CONSTRAINT chk_instance_puzzle_payload
                                      CHECK (jsonb_typeof(puzzle_payload) = 'object'),

                                  CONSTRAINT chk_instance_validation_payload
                                      CHECK (jsonb_typeof(validation_payload) = 'object')
);


-- Puzzle attempts
CREATE TABLE puzzle_attempts (
                                 id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                 puzzle_instance_id UUID NOT NULL REFERENCES puzzle_instances(id),
                                 correct BOOLEAN NOT NULL,
                                 attempted_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);


-- Unlocked rewards
CREATE TABLE rewards (
                         id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                         game_session_id UUID NOT NULL,
                         campaign_puzzle_id UUID NOT NULL,
                         final_instance_id UUID NOT NULL,
                         reward_digit SMALLINT NOT NULL,
                         unlocked_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                         CONSTRAINT fk_reward_puzzle_instance
                             FOREIGN KEY (
                                          final_instance_id,
                                          game_session_id,
                                          campaign_puzzle_id
                                 )
                                 REFERENCES puzzle_instances (
                                                              id,
                                                              game_session_id,
                                                              campaign_puzzle_id
                                     ),

                         CONSTRAINT uq_session_puzzle_reward
                             UNIQUE (game_session_id, campaign_puzzle_id),

                         CONSTRAINT chk_reward_digit
                             CHECK (reward_digit BETWEEN 0 AND 9)
);


-- Indexes
CREATE INDEX idx_puzzle_attempts_instance_date
    ON puzzle_attempts(puzzle_instance_id, attempted_at);