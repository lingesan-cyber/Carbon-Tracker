-- V10: Add FAILED status to goals and celebration_shown / has_activity_data columns

-- 1. Update goals status constraint to support FAILED
ALTER TABLE goals DROP CONSTRAINT IF EXISTS goals_status_check;
ALTER TABLE goals ADD CONSTRAINT goals_status_check 
    CHECK (status IN ('ACTIVE', 'COMPLETED', 'CANCELLED', 'PAUSED', 'FAILED'));

-- 2. Add celebration_shown and has_activity_data columns
ALTER TABLE goals ADD COLUMN IF NOT EXISTS celebration_shown BOOLEAN DEFAULT FALSE;
ALTER TABLE goals ADD COLUMN IF NOT EXISTS has_activity_data BOOLEAN DEFAULT FALSE;

-- 3. Mark existing completed goals as celebration_shown so past goals do not re-trigger celebration popups
UPDATE goals SET celebration_shown = TRUE WHERE status = 'COMPLETED';

-- 4. Set has_activity_data = true for goals where current_emissions > 0
UPDATE goals SET has_activity_data = TRUE WHERE current_emissions > 0;
