CREATE TABLE campaigns (
                           id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                           name VARCHAR(100) NOT NULL,
                           slug VARCHAR(80) UNIQUE,
                           visibility VARCHAR(20) NOT NULL,
                           generation_mode VARCHAR(20) NOT NULL,
                           theme_key VARCHAR(50) NOT NULL,
                           active BOOLEAN NOT NULL DEFAULT FALSE,
                           created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                           CONSTRAINT chk_campaign_visibility
                               CHECK (visibility IN ('PUBLIC', 'PRIVATE')),

                           CONSTRAINT chk_campaign_generation_mode
                               CHECK (generation_mode IN ('FIXED', 'PROCEDURAL')),

                           CONSTRAINT chk_campaign_public_slug
                               CHECK (
                                   (visibility = 'PUBLIC' AND slug IS NOT NULL)
                                       OR
                                   (visibility = 'PRIVATE' AND slug IS NULL)
                                   )
);


CREATE TABLE campaign_puzzles (
                                  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                  campaign_id UUID NOT NULL REFERENCES campaigns(id),
                                  puzzle_type VARCHAR(50) NOT NULL,
                                  position INTEGER NOT NULL,
                                  phase_count INTEGER NOT NULL DEFAULT 4,
                                  configuration JSONB NOT NULL DEFAULT '{}'::jsonb,

                                  CONSTRAINT uq_campaign_puzzle_position
                                      UNIQUE (campaign_id, position),

                                  CONSTRAINT chk_campaign_puzzle_position
                                      CHECK (position > 0),

                                  CONSTRAINT chk_campaign_puzzle_phase_count
                                      CHECK (phase_count > 0),

                                  CONSTRAINT chk_campaign_puzzle_configuration
                                      CHECK (jsonb_typeof(configuration) = 'object')
);