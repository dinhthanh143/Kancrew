-- ============================================================================
-- Kancrew — Core PostgreSQL 16 Schema (Flyway V2)
-- Covers Dual-Scope RBAC, Contacts & Crew Presets, Kanban Flow, AI & Agentic,
-- Notifications & Webhooks, Activity & Security Audit Logs.
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- 1. Users (Global Role & @username identity)
CREATE TABLE users (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    username        VARCHAR(30)  NOT NULL UNIQUE,
    email           VARCHAR(255) NOT NULL UNIQUE,
    password_hash   VARCHAR(255) NOT NULL,
    full_name       VARCHAR(120) NOT NULL,
    avatar_url      VARCHAR(500),
    system_role     VARCHAR(20)  NOT NULL DEFAULT 'STANDARD_USER'
                        CHECK (system_role IN ('SYSTEM_ADMIN', 'STANDARD_USER')),
    status          VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE'
                        CHECK (status IN ('ACTIVE', 'SUSPENDED')),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_users_username_format CHECK (username ~ '^[a-z0-9._-]{3,30}$')
);

CREATE INDEX idx_users_username ON users (username);
CREATE INDEX idx_users_email ON users (email);

-- 2. Personal Contacts & Crew Presets
CREATE TABLE user_contacts (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_user_id   UUID         NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    contact_user_id UUID         REFERENCES users(id) ON DELETE SET NULL,
    alias_name      VARCHAR(120) NOT NULL,
    email           VARCHAR(255) NOT NULL,
    username        VARCHAR(30),
    default_role    VARCHAR(20)  NOT NULL DEFAULT 'MEMBER'
                        CHECK (default_role IN ('OWNER', 'MEMBER', 'VIEWER')),
    group_name      VARCHAR(80),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (owner_user_id, email)
);

CREATE INDEX idx_user_contacts_owner ON user_contacts (owner_user_id);
CREATE INDEX idx_user_contacts_group ON user_contacts (owner_user_id, group_name);

-- 3. Projects
CREATE TABLE projects (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    key_prefix       VARCHAR(10)  NOT NULL DEFAULT 'KC',
    name             VARCHAR(150) NOT NULL,
    description      TEXT,
    owner_id         UUID         NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    ai_enabled       BOOLEAN      NOT NULL DEFAULT TRUE,
    allow_member_ai  BOOLEAN      NOT NULL DEFAULT TRUE,
    ai_monthly_quota INT          NOT NULL DEFAULT 100000,
    email_notify     BOOLEAN      NOT NULL DEFAULT TRUE,
    status           VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE'
                         CHECK (status IN ('ACTIVE', 'ARCHIVED')),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_projects_owner ON projects (owner_id);
CREATE INDEX idx_projects_status ON projects (status);

-- 4. Project Members (Project-scoped RBAC)
CREATE TABLE project_members (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    project_id  UUID        NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    user_id     UUID        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role        VARCHAR(20) NOT NULL CHECK (role IN ('OWNER', 'MEMBER', 'VIEWER')),
    joined_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (project_id, user_id)
);

CREATE INDEX idx_project_members_project ON project_members (project_id);
CREATE INDEX idx_project_members_user ON project_members (user_id);

-- 5. Project Invitations (@username or email + token)
CREATE TABLE project_invitations (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    project_id      UUID         NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    invited_by      UUID         NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    target_email    VARCHAR(255) NOT NULL,
    target_username VARCHAR(30),
    role            VARCHAR(20)  NOT NULL CHECK (role IN ('OWNER', 'MEMBER', 'VIEWER')),
    token_hash      VARCHAR(255) NOT NULL UNIQUE,
    status          VARCHAR(20)  NOT NULL DEFAULT 'PENDING'
                        CHECK (status IN ('PENDING', 'ACCEPTED', 'EXPIRED', 'REVOKED')),
    expires_at      TIMESTAMPTZ  NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_project_invitations_project ON project_invitations (project_id);
CREATE INDEX idx_project_invitations_email ON project_invitations (target_email);

-- 6. Outgoing Webhooks (Zalo Bot / Zalo OA / n8n / Generic JSON)
CREATE TABLE project_webhooks (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    project_id  UUID         NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    name        VARCHAR(100) NOT NULL,
    provider    VARCHAR(30)  NOT NULL CHECK (provider IN ('ZALO_BOT', 'ZALO_OA', 'N8N', 'GENERIC')),
    webhook_url VARCHAR(500) NOT NULL,
    events_json JSONB        NOT NULL DEFAULT '[]'::jsonb,
    is_active   BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_project_webhooks_project ON project_webhooks (project_id);

-- 7. Kanban Columns (with WIP Limit & Done flag)
CREATE TABLE columns (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    project_id     UUID         NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    name           VARCHAR(80)  NOT NULL,
    position       INT          NOT NULL,
    wip_limit      INT          CHECK (wip_limit IS NULL OR wip_limit > 0),
    is_done_column BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_columns_project_pos ON columns (project_id, position);

-- 8. User Stories (Input for AI 1 Story Breakdown)
CREATE TABLE user_stories (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    project_id          UUID         NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    title               VARCHAR(200) NOT NULL,
    description         TEXT,
    acceptance_criteria TEXT,
    priority            VARCHAR(15)  NOT NULL DEFAULT 'MEDIUM'
                            CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH', 'URGENT')),
    created_by          UUID         NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_user_stories_project ON user_stories (project_id);

-- 9. Tasks / Cards
CREATE TABLE tasks (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    project_id          UUID         NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    column_id           UUID         NOT NULL REFERENCES columns(id) ON DELETE CASCADE,
    story_id            UUID         REFERENCES user_stories(id) ON DELETE SET NULL,
    assignee_id         UUID         REFERENCES users(id) ON DELETE SET NULL,
    task_key            VARCHAR(20)  NOT NULL,
    title               VARCHAR(255) NOT NULL,
    description         TEXT,
    priority            VARCHAR(15)  NOT NULL DEFAULT 'MEDIUM'
                            CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH', 'URGENT')),
    due_date            TIMESTAMPTZ,
    estimate_hours      NUMERIC(5,2),
    position            INT          NOT NULL DEFAULT 0,
    is_blocked          BOOLEAN      NOT NULL DEFAULT FALSE,
    blocked_reason      TEXT,
    created_by_ai       BOOLEAN      NOT NULL DEFAULT FALSE,
    moved_to_column_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    completed_at        TIMESTAMPTZ,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (project_id, task_key)
);

CREATE INDEX idx_tasks_project_col ON tasks (project_id, column_id, position);
CREATE INDEX idx_tasks_assignee ON tasks (assignee_id);
CREATE INDEX idx_tasks_due_date ON tasks (due_date);

-- 10. Subtasks
CREATE TABLE subtasks (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    task_id      UUID         NOT NULL REFERENCES tasks(id) ON DELETE CASCADE,
    title        VARCHAR(255) NOT NULL,
    is_completed BOOLEAN      NOT NULL DEFAULT FALSE,
    position     INT          NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_subtasks_task ON subtasks (task_id, position);

-- 11. Comments (@mention support)
CREATE TABLE comments (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    task_id    UUID        NOT NULL REFERENCES tasks(id) ON DELETE CASCADE,
    user_id    UUID        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    content    TEXT        NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_comments_task ON comments (task_id, created_at);

-- 12. AI Weekly Reports (Hybrid Deterministic SQL + LLM Snapshot)
CREATE TABLE ai_weekly_reports (
    id                         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    project_id                 UUID        NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    period_start               DATE        NOT NULL,
    period_end                 DATE        NOT NULL,
    deterministic_metrics_json JSONB       NOT NULL,
    ai_summary_json            JSONB,
    trigger_type               VARCHAR(20) NOT NULL CHECK (trigger_type IN ('SCHEDULED', 'ON_DEMAND')),
    triggered_by               UUID        REFERENCES users(id) ON DELETE SET NULL,
    created_at                 TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_ai_weekly_reports_project ON ai_weekly_reports (project_id, created_at DESC);

-- 13. AI Usage Logs (Observability & Cost / Quota Tracking)
CREATE TABLE ai_usage_logs (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    project_id         UUID          REFERENCES projects(id) ON DELETE SET NULL,
    user_id            UUID          REFERENCES users(id) ON DELETE SET NULL,
    feature            VARCHAR(40)   NOT NULL CHECK (feature IN ('STORY_BREAKDOWN', 'WEEKLY_REPORT')),
    model              VARCHAR(80)   NOT NULL,
    prompt_tokens      INT           NOT NULL DEFAULT 0,
    completion_tokens  INT           NOT NULL DEFAULT 0,
    estimated_cost_usd NUMERIC(10,6) NOT NULL DEFAULT 0,
    latency_ms         INT           NOT NULL DEFAULT 0,
    status             VARCHAR(20)   NOT NULL CHECK (status IN ('SUCCESS', 'RETRY_SUCCESS', 'FAILED', 'FALLBACK')),
    error_code         VARCHAR(80),
    created_at         TIMESTAMPTZ   NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_ai_usage_logs_project ON ai_usage_logs (project_id, created_at DESC);
CREATE INDEX idx_ai_usage_logs_created ON ai_usage_logs (created_at DESC);

-- 14. In-App Notifications
CREATE TABLE notifications (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    UUID         NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    type       VARCHAR(40)  NOT NULL,
    title      VARCHAR(180) NOT NULL,
    body       TEXT         NOT NULL,
    link       VARCHAR(255),
    is_read    BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_notifications_user_unread ON notifications (user_id, is_read, created_at DESC);

-- 15. Board Activity Logs
CREATE TABLE activity_logs (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    project_id    UUID        NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    task_id       UUID        REFERENCES tasks(id) ON DELETE SET NULL,
    actor_user_id UUID        REFERENCES users(id) ON DELETE SET NULL,
    actor_type    VARCHAR(20) NOT NULL DEFAULT 'USER' CHECK (actor_type IN ('USER', 'AI', 'SYSTEM')),
    action        VARCHAR(80) NOT NULL,
    details_json  JSONB,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_activity_logs_project ON activity_logs (project_id, created_at DESC);
CREATE INDEX idx_activity_logs_task ON activity_logs (task_id, created_at DESC);

-- 16. Security Audit Logs (Append-only System Admin oversight)
CREATE TABLE security_audit_logs (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    actor_user_id UUID        REFERENCES users(id) ON DELETE SET NULL,
    action        VARCHAR(80) NOT NULL,
    target_type   VARCHAR(50) NOT NULL,
    target_id     VARCHAR(80),
    metadata_json JSONB,
    ip_address    VARCHAR(45),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_security_audit_logs_created ON security_audit_logs (created_at DESC);

-- 17. System Settings (Global AI Kill-Switch & Platform Config)
CREATE TABLE system_settings (
    setting_key   VARCHAR(80) PRIMARY KEY,
    setting_value JSONB       NOT NULL,
    updated_by    UUID        REFERENCES users(id) ON DELETE SET NULL,
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
