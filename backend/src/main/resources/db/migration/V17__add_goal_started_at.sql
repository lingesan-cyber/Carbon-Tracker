-- V17: Add exact goal start timestamp so pre-creation activities are excluded from goal-period progress

ALTER TABLE goals
    ADD COLUMN IF NOT EXISTS started_at TIMESTAMP WITH TIME ZONE;

-- Preserve backdated goals (start_date < creation date) while anchoring same-day/future goals to their creation timestamp.
UPDATE goals
   SET started_at = created_at
 WHERE started_at IS NULL
   AND created_at IS NOT NULL
   AND (start_date IS NULL OR start_date >= CAST(created_at AS DATE));
