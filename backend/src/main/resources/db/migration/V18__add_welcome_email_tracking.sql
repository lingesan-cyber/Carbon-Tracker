-- V18: Add first-login welcome email tracking columns safely without triggering emails for existing accounts

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS welcome_email_eligible BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS welcome_email_status VARCHAR(20) NOT NULL DEFAULT 'NONE',
    ADD COLUMN IF NOT EXISTS welcome_email_sent_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE organizations
    ADD COLUMN IF NOT EXISTS welcome_email_eligible BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS welcome_email_status VARCHAR(20) NOT NULL DEFAULT 'NONE',
    ADD COLUMN IF NOT EXISTS welcome_email_sent_at TIMESTAMP WITH TIME ZONE;
