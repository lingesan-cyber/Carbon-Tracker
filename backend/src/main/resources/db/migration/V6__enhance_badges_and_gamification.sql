-- V6: Enhance Badges and Gamification Center

-- 1. Add tier, category, and xp_reward columns to badges table
ALTER TABLE badges
    ADD COLUMN IF NOT EXISTS tier VARCHAR(20) DEFAULT 'BRONZE',
    ADD COLUMN IF NOT EXISTS category VARCHAR(50) DEFAULT 'GENERAL',
    ADD COLUMN IF NOT EXISTS xp_reward INT DEFAULT 50;

-- 2. Update existing initial badges with proper metadata
UPDATE badges SET tier = 'BRONZE', category = 'GENERAL', xp_reward = 50 WHERE name = 'First Step';
UPDATE badges SET tier = 'BRONZE', category = 'GENERAL', xp_reward = 75 WHERE name = 'Green Routine';
UPDATE badges SET tier = 'BRONZE', category = 'GENERAL', xp_reward = 50 WHERE name = 'Impact Tracker';
UPDATE badges SET tier = 'BRONZE', category = 'GENERAL', xp_reward = 50 WHERE name = 'Low Carbon Start';

-- 3. Insert rich, comprehensive badges across Bronze, Silver, Gold, Platinum tiers and diverse categories
INSERT INTO badges (name, description, icon, criteria_type, criteria_value, tier, category, xp_reward, is_active)
VALUES
    -- General Activities
    ('Active Footprint', 'Log 15 carbon activities on the platform.', 'Footprints', 'TOTAL_ACTIVITIES', 15.0000, 'SILVER', 'GENERAL', 150, TRUE),
    ('Century Club', 'Log 100 activities on the platform.', 'Award', 'TOTAL_ACTIVITIES', 100.0000, 'PLATINUM', 'GENERAL', 750, TRUE),

    -- Transportation
    ('Commute Hero', 'Log 5 low-emission transit or cycling commutes.', 'Train', 'TRANSPORTATION_ACTIVITIES', 5.0000, 'BRONZE', 'TRANSPORTATION', 100, TRUE),
    ('Transit Champion', 'Log 25 low-emission transit or cycling commutes.', 'Train', 'TRANSPORTATION_ACTIVITIES', 25.0000, 'SILVER', 'TRANSPORTATION', 250, TRUE),
    ('Eco Navigator', 'Log 50 low-emission transit or cycling commutes.', 'Train', 'TRANSPORTATION_ACTIVITIES', 50.0000, 'GOLD', 'TRANSPORTATION', 500, TRUE),

    -- Energy
    ('Energy Guardian', 'Log 5 household energy conservation records.', 'SunMedium', 'ENERGY_ACTIVITIES', 5.0000, 'BRONZE', 'ENERGY', 100, TRUE),
    ('Grid Conscious', 'Log 20 household energy conservation records.', 'SunMedium', 'ENERGY_ACTIVITIES', 20.0000, 'SILVER', 'ENERGY', 250, TRUE),

    -- Food & Diet
    ('Plant Power', 'Log 5 plant-based or vegetarian meals.', 'Leaf', 'FOOD_ACTIVITIES', 5.0000, 'BRONZE', 'FOOD', 100, TRUE),
    ('Diet Pioneer', 'Log 25 plant-based or vegetarian meals.', 'Leaf', 'FOOD_ACTIVITIES', 25.0000, 'SILVER', 'FOOD', 250, TRUE),

    -- Waste & Recycling
    ('Zero Waste Warrior', 'Log 5 recycling or composting activities.', 'Recycle', 'WASTE_ACTIVITIES', 5.0000, 'BRONZE', 'WASTE', 100, TRUE),
    ('Circular Steward', 'Log 20 recycling or composting activities.', 'Recycle', 'WASTE_ACTIVITIES', 20.0000, 'SILVER', 'WASTE', 250, TRUE),

    -- Logging Streak & Consistency
    ('Streak Starter', 'Maintain an active activity logging streak of 3 consecutive days.', 'Flame', 'STREAK_DAYS', 3.0000, 'BRONZE', 'STREAK', 75, TRUE),
    ('Consistency Pro', 'Maintain an active activity logging streak of 7 consecutive days.', 'Flame', 'STREAK_DAYS', 7.0000, 'SILVER', 'STREAK', 200, TRUE),
    ('Habit Master', 'Maintain an active activity logging streak of 14 consecutive days.', 'Flame', 'STREAK_DAYS', 14.0000, 'GOLD', 'STREAK', 400, TRUE),
    ('Sustainability Titan', 'Maintain an active activity logging streak of 30 consecutive days.', 'ShieldCheck', 'STREAK_DAYS', 30.0000, 'PLATINUM', 'STREAK', 1000, TRUE)
ON CONFLICT (name) DO NOTHING;

-- 4. Create index for efficient querying
CREATE INDEX IF NOT EXISTS idx_badges_tier ON badges(tier);
CREATE INDEX IF NOT EXISTS idx_badges_category ON badges(category);
CREATE INDEX IF NOT EXISTS idx_badges_criteria_type ON badges(criteria_type);
