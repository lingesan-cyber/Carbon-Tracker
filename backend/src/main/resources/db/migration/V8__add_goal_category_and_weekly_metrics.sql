-- V8: Add goal category and enhanced weekly metrics

-- 1. Add category to goals table
ALTER TABLE goals
    ADD COLUMN IF NOT EXISTS category VARCHAR(50);

-- 2. Add enhanced tracking columns to weekly_goal_progress
ALTER TABLE weekly_goal_progress
    ADD COLUMN IF NOT EXISTS previous_week_emission NUMERIC(14,4),
    ADD COLUMN IF NOT EXISTS cumulative_emission NUMERIC(14,4) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS daily_average_emission NUMERIC(14,4) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS target_trend_emission NUMERIC(14,4) NOT NULL DEFAULT 0;

CREATE INDEX IF NOT EXISTS idx_goals_user_category ON goals(user_id, category);
