-- V21: Admin profile metadata (phone, profile photo, last login timestamp) and admin notification preferences

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS phone VARCHAR(40),
    ADD COLUMN IF NOT EXISTS profile_photo_file_name VARCHAR(255),
    ADD COLUMN IF NOT EXISTS profile_photo_content_type VARCHAR(100),
    ADD COLUMN IF NOT EXISTS profile_photo_updated_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS last_login_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS admin_email_notifications BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS admin_in_app_notifications BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS admin_org_verification_notifications BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS admin_support_ticket_notifications BOOLEAN NOT NULL DEFAULT TRUE;
