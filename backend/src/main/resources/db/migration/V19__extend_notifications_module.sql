-- V19: Extend goal_notifications into a unified, role-aware Notifications module for Individual, Admin, and Organization accounts

-- 1. Allow organization-scoped notifications without requiring user_id
ALTER TABLE goal_notifications
    ALTER COLUMN user_id DROP NOT NULL;

-- 2. Add role, organization, categorization, structured reference, and translation metadata columns
ALTER TABLE goal_notifications
    ADD COLUMN IF NOT EXISTS organization_id BIGINT,
    ADD COLUMN IF NOT EXISTS recipient_role VARCHAR(30) NOT NULL DEFAULT 'USER',
    ADD COLUMN IF NOT EXISTS category VARCHAR(50) NOT NULL DEFAULT 'GENERAL',
    ADD COLUMN IF NOT EXISTS title VARCHAR(200),
    ADD COLUMN IF NOT EXISTS reference_type VARCHAR(60),
    ADD COLUMN IF NOT EXISTS reference_id BIGINT,
    ADD COLUMN IF NOT EXISTS action_url VARCHAR(255),
    ADD COLUMN IF NOT EXISTS translation_key VARCHAR(120),
    ADD COLUMN IF NOT EXISTS translation_params TEXT,
    ADD COLUMN IF NOT EXISTS read_at TIMESTAMP WITH TIME ZONE;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'fk_goal_notification_organization'
    ) THEN
        ALTER TABLE goal_notifications
            ADD CONSTRAINT fk_goal_notification_organization
            FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE CASCADE;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'uq_org_notification_event'
    ) THEN
        ALTER TABLE goal_notifications
            ADD CONSTRAINT uq_org_notification_event UNIQUE (organization_id, event_key);
    END IF;
END $$;

-- 3. Safely classify existing notifications without deleting or resetting any records
UPDATE goal_notifications n
   SET recipient_role = 'ADMIN',
       category = 'SUPPORT',
       action_url = COALESCE(action_url, '/admin/support')
  FROM users u
 WHERE n.user_id = u.id
   AND u.role = 'ADMIN'
   AND n.notification_type IN ('SUPPORT_TICKET_CREATED', 'SUPPORT_USER_REPLY');

UPDATE goal_notifications
   SET category = 'SUPPORT',
       action_url = COALESCE(action_url, '/support')
 WHERE recipient_role = 'USER'
   AND notification_type LIKE 'SUPPORT_%';

UPDATE goal_notifications
   SET category = 'GOALS',
       action_url = COALESCE(action_url, '/goals')
 WHERE recipient_role = 'USER'
   AND (goal_id IS NOT NULL OR category = 'GENERAL');

-- 4. Indexes for fast role-scoped pagination, unread counting, and chronological sorting
CREATE INDEX IF NOT EXISTS idx_notifications_user_role_created
    ON goal_notifications(user_id, recipient_role, is_read, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_notifications_org_created
    ON goal_notifications(organization_id, recipient_role, is_read, created_at DESC);
