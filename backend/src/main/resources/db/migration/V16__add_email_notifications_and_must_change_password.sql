-- V16: Employee temporary credential flag, user language & email notification preferences, and goal completion email tracking

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS must_change_password BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS preferred_language VARCHAR(16) NOT NULL DEFAULT 'en',
    ADD COLUMN IF NOT EXISTS email_goal_notifications BOOLEAN NOT NULL DEFAULT TRUE;

ALTER TABLE goals
    ADD COLUMN IF NOT EXISTS completed_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS completion_email_status VARCHAR(30) NOT NULL DEFAULT 'NONE',
    ADD COLUMN IF NOT EXISTS completion_email_sent_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS completion_email_attempts INT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS completion_email_last_error TEXT;

-- Mark pre-existing already-completed goals so historical completions are not retrospectively emailed
UPDATE goals
SET completion_email_status = 'LEGACY_COMPLETED'
WHERE status = 'COMPLETED'
  AND completion_email_status = 'NONE';

CREATE INDEX IF NOT EXISTS idx_goals_completion_email_status
    ON goals(completion_email_status);
