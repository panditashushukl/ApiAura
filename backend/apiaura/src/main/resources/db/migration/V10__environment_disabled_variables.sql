ALTER TABLE environments
    ADD COLUMN IF NOT EXISTS disabled_variables jsonb NOT NULL DEFAULT '[]'::jsonb;
