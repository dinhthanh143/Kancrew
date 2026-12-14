-- ============================================================================
-- Kancrew — Auth Tokens, OAuth Accounts, Webhook Delivery Logs & Hardening (V4)
-- Supports Token Rotation + Family Reuse Detection, Reset/Verify flows,
-- Google OAuth2 account linking, and Outgoing Webhook delivery auditing.
-- ============================================================================

-- 1. Refresh Tokens (SHA-256 hash only, Rotation chain & Family Reuse Detection)
CREATE TABLE refresh_tokens (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id               UUID         NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    family_id             UUID         NOT NULL,
    token_hash            VARCHAR(255) NOT NULL UNIQUE,
    replaced_by_token_id  UUID         REFERENCES refresh_tokens(id) ON DELETE SET NULL,
    user_agent            VARCHAR(500),
    ip_address            VARCHAR(45),
    last_used_at          TIMESTAMPTZ,
    expires_at            TIMESTAMPTZ  NOT NULL,
    revoked_at            TIMESTAMPTZ,
    revoked_reason        VARCHAR(80),
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_refresh_tokens_user_active ON refresh_tokens (user_id, revoked_at, expires_at);
CREATE INDEX idx_refresh_tokens_family ON refresh_tokens (family_id);
CREATE INDEX idx_refresh_tokens_expires ON refresh_tokens (expires_at);

-- 2. Password Reset Tokens (One-time, short TTL, SHA-256 hash)
CREATE TABLE password_reset_tokens (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id      UUID         NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash   VARCHAR(255) NOT NULL UNIQUE,
    expires_at   TIMESTAMPTZ  NOT NULL,
    used_at      TIMESTAMPTZ,
    requested_ip VARCHAR(45),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_password_reset_tokens_user ON password_reset_tokens (user_id, expires_at);

-- 3. Email Verification Tokens (SHA-256 hash)
CREATE TABLE email_verification_tokens (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID         NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    email       VARCHAR(255) NOT NULL,
    token_hash  VARCHAR(255) NOT NULL UNIQUE,
    expires_at  TIMESTAMPTZ  NOT NULL,
    verified_at TIMESTAMPTZ,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_email_verification_tokens_user ON email_verification_tokens (user_id, expires_at);

-- 4. OAuth Accounts (Google OAuth2 account linking)
CREATE TABLE oauth_accounts (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id          UUID         NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    provider         VARCHAR(30)  NOT NULL CHECK (provider IN ('GOOGLE')),
    provider_user_id VARCHAR(255) NOT NULL,
    provider_email   VARCHAR(255),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (provider, provider_user_id),
    UNIQUE (user_id, provider)
);

CREATE INDEX idx_oauth_accounts_user ON oauth_accounts (user_id);

-- 5. Outgoing Webhook Delivery Logs (HMAC signed deliveries, retries & SSRF audit)
CREATE TABLE webhook_delivery_logs (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    webhook_id       UUID         NOT NULL REFERENCES project_webhooks(id) ON DELETE CASCADE,
    project_id       UUID         NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    event_type       VARCHAR(50)  NOT NULL,
    payload_json     JSONB        NOT NULL,
    http_status      INT,
    response_snippet TEXT,
    attempt_count    INT          NOT NULL DEFAULT 1 CHECK (attempt_count >= 1),
    latency_ms       INT          NOT NULL DEFAULT 0 CHECK (latency_ms >= 0),
    status           VARCHAR(20)  NOT NULL CHECK (status IN ('SUCCESS', 'FAILED', 'RETRYING', 'BLOCKED_SSRF')),
    is_test          BOOLEAN      NOT NULL DEFAULT FALSE,
    error_message    VARCHAR(500),
    delivered_at     TIMESTAMPTZ,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_webhook_delivery_logs_webhook ON webhook_delivery_logs (webhook_id, created_at DESC);
CREATE INDEX idx_webhook_delivery_logs_project ON webhook_delivery_logs (project_id, created_at DESC);

-- 6. Hardening existing tables for Auth, OAuth onboarding, Webhooks & Query Performance
ALTER TABLE users
    ALTER COLUMN password_hash DROP NOT NULL,
    ADD COLUMN IF NOT EXISTS email_verified BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS onboarding_completed BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS failed_login_attempts INT NOT NULL DEFAULT 0 CHECK (failed_login_attempts >= 0),
    ADD COLUMN IF NOT EXISTS locked_until TIMESTAMPTZ;

ALTER TABLE project_webhooks
    ADD COLUMN IF NOT EXISTS signing_secret_encrypted VARCHAR(500),
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

ALTER TABLE projects
    ADD CONSTRAINT chk_projects_key_prefix CHECK (key_prefix ~ '^[A-Z0-9]{2,10}$'),
    ADD CONSTRAINT chk_projects_ai_quota_nonneg CHECK (ai_monthly_quota >= 0);

CREATE INDEX idx_project_invitations_pending_exp
    ON project_invitations (expires_at)
    WHERE status = 'PENDING';

CREATE INDEX idx_tasks_overdue
    ON tasks (project_id, due_date)
    WHERE completed_at IS NULL AND due_date IS NOT NULL;

CREATE INDEX idx_ai_usage_logs_user
    ON ai_usage_logs (user_id, created_at DESC);
