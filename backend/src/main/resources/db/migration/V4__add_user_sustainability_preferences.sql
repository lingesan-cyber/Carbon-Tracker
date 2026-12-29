ALTER TABLE users
    ADD COLUMN city VARCHAR(100),
    ADD COLUMN country VARCHAR(100),
    ADD COLUMN preferred_transportation_mode VARCHAR(50),
    ADD COLUMN preferred_diet_type VARCHAR(50),
    ADD COLUMN household_size INTEGER,
    ADD COLUMN sustainability_goal VARCHAR(255),
    ADD COLUMN target_carbon_reduction_percentage NUMERIC(5,2);

ALTER TABLE users
    ADD CONSTRAINT chk_users_household_size
        CHECK (household_size IS NULL OR household_size > 0),
    ADD CONSTRAINT chk_users_target_carbon_reduction_percentage
        CHECK (target_carbon_reduction_percentage IS NULL
            OR (target_carbon_reduction_percentage >= 0
                AND target_carbon_reduction_percentage <= 100));
