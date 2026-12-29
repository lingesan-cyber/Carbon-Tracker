-- V7: Create Recommendation History Table for Permanent Storage
CREATE TABLE IF NOT EXISTS recommendation_history (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    language VARCHAR(10) NOT NULL DEFAULT 'en',
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    total_emissions_kg NUMERIC(10, 2) NOT NULL DEFAULT 0,
    total_activities_logged BIGINT NOT NULL DEFAULT 0,
    total_potential_reduction_kg NUMERIC(10, 2) NOT NULL DEFAULT 0,
    total_potential_reduction_percentage NUMERIC(5, 2) NOT NULL DEFAULT 0,
    ai_summary TEXT,
    recommendations_count INT NOT NULL DEFAULT 0,
    payload_json TEXT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_rec_hist_user_created ON recommendation_history(user_id, created_at DESC);
