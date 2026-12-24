-- ============================================================================
-- Kancrew — AI Usage Copilot Feature Constraint & Rate/Quota Index (Flyway V5)
-- Extends ai_usage_logs.feature to allow BOARD_COPILOT alongside STORY_BREAKDOWN
-- and WEEKLY_REPORT, and adds per-user lookup index.
-- ============================================================================

ALTER TABLE ai_usage_logs
    DROP CONSTRAINT IF EXISTS ai_usage_logs_feature_check,
    ADD CONSTRAINT chk_ai_usage_logs_feature
        CHECK (feature IN ('STORY_BREAKDOWN', 'WEEKLY_REPORT', 'BOARD_COPILOT'));

CREATE INDEX IF NOT EXISTS idx_ai_usage_logs_user_created
    ON ai_usage_logs (user_id, created_at DESC);
