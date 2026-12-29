-- V22: Create Daily Routine / Recurring Activities tables with database-level duplicate prevention

CREATE TABLE IF NOT EXISTS daily_routines (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL,
    routine_name VARCHAR(120) NOT NULL,
    category VARCHAR(50) NOT NULL,
    activity_type VARCHAR(80) NOT NULL,
    quantity NUMERIC(12, 4) NOT NULL CHECK (quantity > 0),
    unit VARCHAR(40) NOT NULL,
    repeat_frequency VARCHAR(20) NOT NULL DEFAULT 'WEEKLY',
    days_of_week VARCHAR(80) NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE,
    logging_time TIME,
    auto_log_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    last_generated_date DATE,
    end_warning_notified BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_daily_routines_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT chk_daily_routines_frequency CHECK (repeat_frequency IN ('DAILY', 'WEEKLY')),
    CONSTRAINT chk_daily_routines_status CHECK (status IN ('ACTIVE', 'PAUSED', 'COMPLETED')),
    CONSTRAINT chk_daily_routines_dates CHECK (end_date IS NULL OR end_date >= start_date)
);

CREATE TABLE IF NOT EXISTS daily_routine_executions (
    id BIGSERIAL PRIMARY KEY,
    routine_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    activity_log_id BIGINT,
    scheduled_date DATE NOT NULL,
    quantity NUMERIC(12, 4) NOT NULL,
    unit VARCHAR(40) NOT NULL,
    co2e_kg NUMERIC(14, 4),
    status VARCHAR(20) NOT NULL,
    error_message VARCHAR(500),
    executed_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_routine_exec_routine FOREIGN KEY (routine_id) REFERENCES daily_routines(id) ON DELETE CASCADE,
    CONSTRAINT fk_routine_exec_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_routine_exec_activity FOREIGN KEY (activity_log_id) REFERENCES activity_logs(id) ON DELETE SET NULL,
    CONSTRAINT chk_routine_exec_status CHECK (status IN ('LOGGED', 'SKIPPED', 'FAILED')),
    CONSTRAINT uq_routine_scheduled_date UNIQUE (routine_id, scheduled_date)
);

CREATE INDEX IF NOT EXISTS idx_daily_routines_user_status
    ON daily_routines(user_id, status);

CREATE INDEX IF NOT EXISTS idx_daily_routines_due
    ON daily_routines(status, auto_log_enabled, start_date, end_date);

CREATE INDEX IF NOT EXISTS idx_routine_exec_user_date
    ON daily_routine_executions(user_id, scheduled_date DESC, id DESC);

CREATE INDEX IF NOT EXISTS idx_routine_exec_routine_status
    ON daily_routine_executions(routine_id, status);
