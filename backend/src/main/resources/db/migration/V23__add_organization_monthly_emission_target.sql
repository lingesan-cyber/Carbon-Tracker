-- Add optional monthly organization emission target (nullable = not yet configured)
ALTER TABLE organizations
    ADD COLUMN IF NOT EXISTS monthly_emission_target_kg NUMERIC(14, 2);
