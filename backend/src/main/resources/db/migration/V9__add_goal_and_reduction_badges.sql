-- V9: Seed Goal Achievement and Carbon Reduction Badges
-- Milestone B: First Goal Achieved
-- Milestone C: Carbon Reduction Milestones (10 kg, 25 kg, 50 kg CO2e)

INSERT INTO badges (name, description, icon, criteria_type, criteria_value, tier, category, xp_reward, is_active)
VALUES
    -- First Goal Achieved
    ('Target Achieved', 'Successfully achieve your first carbon reduction goal.', 'CheckCircle2', 'GOAL_COMPLETED', 1.0000, 'BRONZE', 'GENERAL', 100, TRUE),

    -- Carbon Reduction Milestones (Verified cumulative savings)
    ('Carbon Saver', 'Achieve 10 kg of verified carbon reduction through sustainability goals.', 'Leaf', 'CARBON_REDUCTION', 10.0000, 'BRONZE', 'GENERAL', 100, TRUE),
    ('Climate Defender', 'Achieve 25 kg of verified carbon reduction through sustainability goals.', 'ShieldCheck', 'CARBON_REDUCTION', 25.0000, 'SILVER', 'GENERAL', 250, TRUE),
    ('Planet Protector', 'Achieve 50 kg of verified carbon reduction through sustainability goals.', 'Award', 'CARBON_REDUCTION', 50.0000, 'GOLD', 'GENERAL', 500, TRUE)
ON CONFLICT (name) DO NOTHING;
