-- V14: Organization Profile, Contact Info, Logo Metadata, and Notification Settings

ALTER TABLE organizations
    ADD COLUMN IF NOT EXISTS contact_email VARCHAR(255),
    ADD COLUMN IF NOT EXISTS contact_phone VARCHAR(40),
    ADD COLUMN IF NOT EXISTS website VARCHAR(255),
    ADD COLUMN IF NOT EXISTS address VARCHAR(255),
    ADD COLUMN IF NOT EXISTS industry VARCHAR(100),
    ADD COLUMN IF NOT EXISTS logo_file_name VARCHAR(255),
    ADD COLUMN IF NOT EXISTS logo_content_type VARCHAR(100),
    ADD COLUMN IF NOT EXISTS logo_size BIGINT,
    ADD COLUMN IF NOT EXISTS logo_updated_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS notify_employee_activity BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS notify_analytics_updates BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS notify_account_alerts BOOLEAN NOT NULL DEFAULT TRUE;
