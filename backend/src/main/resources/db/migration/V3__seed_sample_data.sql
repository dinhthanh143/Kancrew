-- ============================================================================
-- Kancrew — Sample Seed Data (Flyway V3)
-- Dev / Demo password for all seeded accounts: "Password123!"
-- ============================================================================

INSERT INTO users (id, username, email, password_hash, full_name, avatar_url, system_role, status)
VALUES
    ('11111111-1111-1111-1111-111111111101', 'admin', 'admin@kancrew.vn',
     '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy',
     'Hệ Thống Admin', NULL, 'SYSTEM_ADMIN', 'ACTIVE'),
    ('11111111-1111-1111-1111-111111111102', 'dinhthanh', 'thanh.dd@kancrew.vn',
     '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy',
     'Đinh Đình Thành', NULL, 'STANDARD_USER', 'ACTIVE'),
    ('11111111-1111-1111-1111-111111111103', 'minhanh', 'anh.nm@kancrew.vn',
     '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy',
     'Nguyễn Minh Anh', NULL, 'STANDARD_USER', 'ACTIVE'),
    ('11111111-1111-1111-1111-111111111104', 'hoangnam', 'nam.lh@kancrew.vn',
     '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy',
     'Lê Hoàng Nam', NULL, 'STANDARD_USER', 'ACTIVE'),
    ('11111111-1111-1111-1111-111111111105', 'thuha', 'ha.pt@kancrew.vn',
     '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy',
     'Phạm Thu Hà', NULL, 'STANDARD_USER', 'ACTIVE'),
    ('11111111-1111-1111-1111-111111111106', 'vanquy', 'quy.nv@kancrew.vn',
     '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy',
     'Ngọ Văn Quý (Mentor)', NULL, 'STANDARD_USER', 'ACTIVE')
ON CONFLICT (id) DO NOTHING;

-- System Settings (Global AI Kill-Switch)
INSERT INTO system_settings (setting_key, setting_value, updated_by)
VALUES
    ('ai_global_kill_switch', '{"enabled": false, "reason": ""}'::jsonb, '11111111-1111-1111-1111-111111111101')
ON CONFLICT (setting_key) DO NOTHING;

-- Personal Contacts & Crew Presets for @dinhthanh
INSERT INTO user_contacts (id, owner_user_id, contact_user_id, alias_name, email, username, default_role, group_name)
VALUES
    ('22222222-2222-2222-2222-222222222201', '11111111-1111-1111-1111-111111111102', '11111111-1111-1111-1111-111111111103',
     'Minh Anh (Frontend)', 'anh.nm@kancrew.vn', 'minhanh', 'MEMBER', 'Core Dev Crew'),
    ('22222222-2222-2222-2222-222222222202', '11111111-1111-1111-1111-111111111102', '11111111-1111-1111-1111-111111111104',
     'Hoàng Nam (Backend)', 'nam.lh@kancrew.vn', 'hoangnam', 'MEMBER', 'Core Dev Crew'),
    ('22222222-2222-2222-2222-222222222203', '11111111-1111-1111-1111-111111111102', '11111111-1111-1111-1111-111111111105',
     'Thu Hà (QA & Tester)', 'ha.pt@kancrew.vn', 'thuha', 'MEMBER', 'QA & Review'),
    ('22222222-2222-2222-2222-222222222204', '11111111-1111-1111-1111-111111111102', '11111111-1111-1111-1111-111111111106',
     'Mentor Ngọ Văn Quý', 'quy.nv@kancrew.vn', 'vanquy', 'VIEWER', 'QA & Review')
ON CONFLICT (id) DO NOTHING;

-- Projects
INSERT INTO projects (id, key_prefix, name, description, owner_id, ai_enabled, allow_member_ai, ai_monthly_quota, email_notify, status)
VALUES
    ('33333333-3333-3333-3333-333333333301', 'KC', 'Kancrew v1.0 Release',
     'Xây dựng bảng Kanban Woody chuẩn Flow tích hợp AI chia task & báo cáo tuần.',
     '11111111-1111-1111-1111-111111111102', TRUE, TRUE, 150000, TRUE, 'ACTIVE'),
    ('33333333-3333-3333-3333-333333333302', 'MB', 'Mobile App Redesign',
     'Thiết kế lại trải nghiệm React Native & đồng bộ thông báo đẩy.',
     '11111111-1111-1111-1111-111111111103', TRUE, TRUE, 80000, TRUE, 'ACTIVE'),
    ('33333333-3333-3333-3333-333333333303', 'MK', 'Q4 Launch Campaign',
     'Kế hoạch truyền thông ra mắt sản phẩm và tài liệu hướng dẫn người dùng.',
     '11111111-1111-1111-1111-111111111104', FALSE, FALSE, 50000, FALSE, 'ACTIVE')
ON CONFLICT (id) DO NOTHING;

-- Project Members
INSERT INTO project_members (id, project_id, user_id, role)
VALUES
    -- Project 1: Kancrew v1.0 Release
    ('44444444-4444-4444-4444-444444444401', '33333333-3333-3333-3333-333333333301', '11111111-1111-1111-1111-111111111102', 'OWNER'),
    ('44444444-4444-4444-4444-444444444402', '33333333-3333-3333-3333-333333333301', '11111111-1111-1111-1111-111111111103', 'MEMBER'),
    ('44444444-4444-4444-4444-444444444403', '33333333-3333-3333-3333-333333333301', '11111111-1111-1111-1111-111111111104', 'MEMBER'),
    ('44444444-4444-4444-4444-444444444404', '33333333-3333-3333-3333-333333333301', '11111111-1111-1111-1111-111111111105', 'MEMBER'),
    ('44444444-4444-4444-4444-444444444405', '33333333-3333-3333-3333-333333333301', '11111111-1111-1111-1111-111111111106', 'VIEWER'),
    -- Project 2: Mobile App Redesign (@dinhthanh is MEMBER)
    ('44444444-4444-4444-4444-444444444406', '33333333-3333-3333-3333-333333333302', '11111111-1111-1111-1111-111111111103', 'OWNER'),
    ('44444444-4444-4444-4444-444444444407', '33333333-3333-3333-3333-333333333302', '11111111-1111-1111-1111-111111111102', 'MEMBER'),
    -- Project 3: Q4 Launch Campaign (@dinhthanh is VIEWER)
    ('44444444-4444-4444-4444-444444444408', '33333333-3333-3333-3333-333333333303', '11111111-1111-1111-1111-111111111104', 'OWNER'),
    ('44444444-4444-4444-4444-444444444409', '33333333-3333-3333-3333-333333333303', '11111111-1111-1111-1111-111111111102', 'VIEWER')
ON CONFLICT (id) DO NOTHING;

-- Columns for Project 1 (Kancrew v1.0 Release)
INSERT INTO columns (id, project_id, name, position, wip_limit, is_done_column)
VALUES
    ('55555555-5555-5555-5555-555555555501', '33333333-3333-3333-3333-333333333301', 'Backlog', 0, NULL, FALSE),
    ('55555555-5555-5555-5555-555555555502', '33333333-3333-3333-3333-333333333301', 'To Do',   1, 5,    FALSE),
    ('55555555-5555-5555-5555-555555555503', '33333333-3333-3333-3333-333333333301', 'Doing',   2, 3,    FALSE),
    ('55555555-5555-5555-5555-555555555504', '33333333-3333-3333-3333-333333333301', 'Review',  3, 3,    FALSE),
    ('55555555-5555-5555-5555-555555555505', '33333333-3333-3333-3333-333333333301', 'Done',    4, NULL, TRUE)
ON CONFLICT (id) DO NOTHING;

-- User Stories for Project 1
INSERT INTO user_stories (id, project_id, title, description, acceptance_criteria, priority, created_by)
VALUES
    ('66666666-6666-6666-6666-666666666601', '33333333-3333-3333-3333-333333333301',
     'Dual-Scope RBAC & Last Owner Guard',
     'Là Project Owner, tôi muốn hệ thống kiểm tra quyền chặt chẽ ở cả tầng System và Project để tránh IDOR và không bao giờ mất Owner cuối cùng.',
     '- Mọi API /projects/{id}/** kiểm tra project_members\n- Cấm Owner cuối cùng tự rời hoặc tự hạ quyền bằng SELECT ... FOR UPDATE',
     'URGENT', '11111111-1111-1111-1111-111111111102'),
    ('66666666-6666-6666-6666-666666666602', '33333333-3333-3333-3333-333333333301',
     'Import Kanban Board từ Trello JSON & CSV',
     'Là người dùng mới chuyển từ Trello/Excel, tôi muốn upload file JSON hoặc CSV để map cột và tạo bảng ngay trong 3 bước.',
     '- Hỗ trợ .json (Trello) và .csv/.xlsx\n- Có bước HITL Preview trước khi bulk-insert',
     'HIGH', '11111111-1111-1111-1111-111111111102')
ON CONFLICT (id) DO NOTHING;

-- Tasks for Project 1 (Showcases Blocked, Overdue, AI Generated, Aging, Priorities, WIP Exceeded)
INSERT INTO tasks (id, project_id, column_id, story_id, assignee_id, task_key, title, description, priority, due_date, estimate_hours, position, is_blocked, blocked_reason, created_by_ai, moved_to_column_at, completed_at)
VALUES
    ('77777777-7777-7777-7777-777777777701', '33333333-3333-3333-3333-333333333301', '55555555-5555-5555-5555-555555555501',
     '66666666-6666-6666-6666-666666666602', '11111111-1111-1111-1111-111111111103',
     'KC-01', 'Thiết kế Parser cho Trello Export JSON',
     'Đọc lists, cards, checklists, due date từ file JSON export của Trello.',
     'MEDIUM', NOW() + INTERVAL '5 days', 4.0, 0, FALSE, NULL, TRUE, NOW() - INTERVAL '2 days', NULL),

    ('77777777-7777-7777-7777-777777777702', '33333333-3333-3333-3333-333333333301', '55555555-5555-5555-5555-555555555502',
     '66666666-6666-6666-6666-666666666601', '11111111-1111-1111-1111-111111111104',
     'KC-02', 'Implement ProjectAccessGuard & IDOR Tests',
     'Kiểm tra project_members cho toàn bộ endpoint /api/v1/projects/{projectId}/**.',
     'URGENT', NOW() + INTERVAL '2 days', 6.0, 0, FALSE, NULL, FALSE, NOW() - INTERVAL '1 day', NULL),

    ('77777777-7777-7777-7777-777777777703', '33333333-3333-3333-3333-333333333301', '55555555-5555-5555-5555-555555555502',
     NULL, '11111111-1111-1111-1111-111111111105',
     'KC-03', 'Viết test case cho Crew Presets 1-click Invite',
     'Kiểm tra invite trùng email/username và gửi token.',
     'LOW', NOW() + INTERVAL '4 days', 3.0, 1, FALSE, NULL, TRUE, NOW() - INTERVAL '4 days', NULL),

    -- Doing column (WIP Limit = 3, has 4 tasks -> exceeds WIP!)
    ('77777777-7777-7777-7777-777777777704', '33333333-3333-3333-3333-333333333301', '55555555-5555-5555-5555-555555555503',
     '66666666-6666-6666-6666-666666666601', '11111111-1111-1111-1111-111111111104',
     'KC-04', 'Last Owner Guard với SELECT FOR UPDATE',
     'Chống race condition khi 2 Owner cùng hạ quyền nhau đồng thời.',
     'URGENT', NOW() - INTERVAL '1 day', 5.0, 0, TRUE, 'Đang chờ @dinhthanh chốt rule xử lý khi project bị Archive.', FALSE, NOW() - INTERVAL '8 days', NULL),

    ('77777777-7777-7777-7777-777777777705', '33333333-3333-3333-3333-333333333301', '55555555-5555-5555-5555-555555555503',
     NULL, '11111111-1111-1111-1111-111111111103',
     'KC-05', 'Xây dựng Woody Kanban Board & Drag-Drop',
     'Áp dụng texture gỗ sồi, card giấy kem và kéo thả mượt với @dnd-kit.',
     'HIGH', NOW() + INTERVAL '1 day', 8.0, 1, FALSE, NULL, FALSE, NOW() - INTERVAL '2 days', NULL),

    ('77777777-7777-7777-7777-777777777706', '33333333-3333-3333-3333-333333333301', '55555555-5555-5555-5555-555555555503',
     NULL, '11111111-1111-1111-1111-111111111102',
     'KC-06', 'Tích hợp Gemini Structured JSON + Retry',
     'Gửi responseMimeType application/json và validate schema bằng Jackson.',
     'HIGH', NOW() - INTERVAL '2 days', 6.0, 2, FALSE, NULL, TRUE, NOW() - INTERVAL '5 days', NULL),

    ('77777777-7777-7777-7777-777777777707', '33333333-3333-3333-3333-333333333301', '55555555-5555-5555-5555-555555555503',
     NULL, '11111111-1111-1111-1111-111111111105',
     'KC-07', 'Cấu hình Outgoing Webhook Zalo Bot',
     'Gửi payload JSON khi có task Blocked hoặc Overdue.',
     'MEDIUM', NOW() + INTERVAL '3 days', 3.5, 3, FALSE, NULL, FALSE, NOW() - INTERVAL '1 day', NULL),

    -- Review column
    ('77777777-7777-7777-7777-777777777708', '33333333-3333-3333-3333-333333333301', '55555555-5555-5555-5555-555555555504',
     NULL, '11111111-1111-1111-1111-111111111103',
     'KC-08', 'Trang Danh bạ cá nhân & Crew Presets UI',
     'Cho phép gom nhóm thành viên mẫu để mời nhanh chỉ với 1 click.',
     'MEDIUM', NOW() + INTERVAL '2 days', 4.0, 0, FALSE, NULL, FALSE, NOW() - INTERVAL '1 day', NULL),

    -- Done column
    ('77777777-7777-7777-7777-777777777709', '33333333-3333-3333-3333-333333333301', '55555555-5555-5555-5555-555555555505',
     NULL, '11111111-1111-1111-1111-111111111102',
     'KC-09', 'Khởi tạo Flyway Migration & Docker Postgres',
     'Thiết lập PostgreSQL 16 + baseline migration V1.',
     'HIGH', NOW() - INTERVAL '3 days', 2.0, 0, FALSE, NULL, FALSE, NOW() - INTERVAL '4 days', NOW() - INTERVAL '3 days')
ON CONFLICT (id) DO NOTHING;

-- Subtasks
INSERT INTO subtasks (id, task_id, title, is_completed, position)
VALUES
    ('88888888-8888-8888-8888-888888888801', '77777777-7777-7777-7777-777777777705', 'Thiết lập CSS variables bảng màu Woody', TRUE, 0),
    ('88888888-8888-8888-8888-888888888802', '77777777-7777-7777-7777-777777777705', 'Kéo thả card giữa các cột với @dnd-kit', TRUE, 1),
    ('88888888-8888-8888-8888-888888888803', '77777777-7777-7777-7777-777777777705', 'Cảnh báo WIP Limit khi vượt ngưỡng', FALSE, 2)
ON CONFLICT (id) DO NOTHING;

-- Comments
INSERT INTO comments (id, task_id, user_id, content)
VALUES
    ('99999999-9999-9999-9999-999999999901', '77777777-7777-7777-7777-777777777704', '11111111-1111-1111-1111-111111111104',
     'Nhờ @dinhthanh xác nhận giúp mình case project bị Archive có cho phép Owner cuối rời không nhé.'),
    ('99999999-9999-9999-9999-999999999902', '77777777-7777-7777-7777-777777777705', '11111111-1111-1111-1111-111111111103',
     'Đã hoàn thiện vân gỗ sồi dịu mắt cho canvas, giữ nguyên giấy kem #FFFDF8 cho card để dễ đọc.')
ON CONFLICT (id) DO NOTHING;

-- Project Webhooks
INSERT INTO project_webhooks (id, project_id, name, provider, webhook_url, events_json, is_active)
VALUES
    ('aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaa01', '33333333-3333-3333-3333-333333333301',
     'Nhóm Zalo Kancrew Dev', 'ZALO_BOT', 'https://bot.zalo.example/webhook/kancrew-dev',
     '["TASK_BLOCKED", "TASK_OVERDUE", "WEEKLY_REPORT_READY"]'::jsonb, TRUE)
ON CONFLICT (id) DO NOTHING;

-- AI Weekly Report Snapshot
INSERT INTO ai_weekly_reports (id, project_id, period_start, period_end, deterministic_metrics_json, ai_summary_json, trigger_type, triggered_by)
VALUES
    ('bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbb01', '33333333-3333-3333-3333-333333333301',
     CURRENT_DATE - 7, CURRENT_DATE,
     '{"totalTasks": 9, "completedThisWeek": 1, "onTimeRate": 67, "overdueCount": 2, "blockedCount": 1, "avgCycleTimeDays": 3.2}'::jsonb,
     '{"executive_summary": "Nhóm đang duy trì nhịp độ ổn định ở giai đoạn nền tảng, tuy nhiên cột Doing hiện đang vượt WIP Limit (4/3).", "bottlenecks": ["Cột Doing vượt ngưỡng WIP (4/3) làm phân tán tập trung.", "Task KC-04 bị Blocked 8 ngày chờ chốt nghiệp vụ Archive."], "late_alerts": ["KC-04 (Quá hạn 1 ngày, Blocked)", "KC-06 (Quá hạn 2 ngày, @dinhthanh)"], "next_week_focus": ["Giải phóng nút thắt KC-04 và KC-06 trước khi kéo thêm task từ To Do.", "Đưa KC-08 từ Review sang Done."]}'::jsonb,
     'ON_DEMAND', '11111111-1111-1111-1111-111111111102')
ON CONFLICT (id) DO NOTHING;

-- AI Usage Logs
INSERT INTO ai_usage_logs (id, project_id, user_id, feature, model, prompt_tokens, completion_tokens, estimated_cost_usd, latency_ms, status, error_code)
VALUES
    ('cccccccc-cccc-cccc-cccc-cccccccccccc', '33333333-3333-3333-3333-333333333301', '11111111-1111-1111-1111-111111111102',
     'STORY_BREAKDOWN', 'gemini-2.5-flash', 1240, 680, 0.000510, 1840, 'SUCCESS', NULL),
    ('cccccccc-cccc-cccc-cccc-cccccccccc02', '33333333-3333-3333-3333-333333333301', '11111111-1111-1111-1111-111111111102',
     'WEEKLY_REPORT', 'gemini-2.5-flash', 1580, 520, 0.000540, 2190, 'RETRY_SUCCESS', 'JSON_SCHEMA_RETRY_1')
ON CONFLICT (id) DO NOTHING;

-- Notifications
INSERT INTO notifications (id, user_id, type, title, body, link, is_read)
VALUES
    ('dddddddd-dddd-dddd-dddd-dddddddddd01', '11111111-1111-1111-1111-111111111102',
     'MENTION', '@hoangnam đã nhắc đến bạn', 'Trong task KC-04: "Nhờ @dinhthanh xác nhận giúp mình..."',
     '/projects/33333333-3333-3333-3333-333333333301/board', FALSE),
    ('dddddddd-dddd-dddd-dddd-dddddddddd02', '11111111-1111-1111-1111-111111111102',
     'TASK_OVERDUE', 'Task KC-06 đã quá hạn 2 ngày', 'Tích hợp Gemini Structured JSON + Retry cần được cập nhật.',
     '/projects/33333333-3333-3333-3333-333333333301/board', FALSE)
ON CONFLICT (id) DO NOTHING;

-- Security Audit Logs
INSERT INTO security_audit_logs (id, actor_user_id, action, target_type, target_id, metadata_json, ip_address)
VALUES
    ('eeeeeeee-eeee-eeee-eeee-eeeeeeeeee01', '11111111-1111-1111-1111-111111111101',
     'SYSTEM_SETTINGS_UPDATED', 'SYSTEM_SETTING', 'ai_global_kill_switch',
     '{"enabled": false}'::jsonb, '127.0.0.1'),
    ('eeeeeeee-eeee-eeee-eeee-eeeeeeeeee02', '11111111-1111-1111-1111-111111111102',
     'MEMBER_ROLE_GRANTED', 'PROJECT_MEMBER', '44444444-4444-4444-4444-444444444405',
     '{"username": "vanquy", "role": "VIEWER"}'::jsonb, '127.0.0.1')
ON CONFLICT (id) DO NOTHING;
