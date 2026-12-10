# Kancrew — System Architecture

## 1. Tech Stack Tổng thể

### Frontend (`frontend/`)
- **Core:** React 19 + TypeScript + Vite
- **Styling:** Tailwind CSS v4 (`@tailwindcss/vite`) + Lucide Icons
- **State & Routing:** Redux Toolkit (`@reduxjs/toolkit`, `react-redux`) + React Router v7
- **Kanban Interaction:** `@dnd-kit/core`, `@dnd-kit/sortable`, `@dnd-kit/utilities`
- **HTTP Client:** Axios (`/api/v1` proxy qua Vite tới `:8080`)

### Backend (`backend/`)
- **Core:** Java 21 (LTS) + Spring Boot 3.4.1 + Maven
- **Security:** Spring Security + Stateless JWT (`jjwt 0.12.6`: Access Token + Refresh Token)
- **Database & Migration:** PostgreSQL 16 + Spring Data JPA + Flyway (`db/migration/V*.sql`)
- **Scheduling & AI:** Spring `@Scheduled` (Cron báo cáo tuần) + `RestClient` + Jackson (LLM + JSON Schema validation)
- **Notifications:** JavaMailSender / SMTP (Email) + `RestClient` (Outgoing JSON Webhook cho Zalo Bot/OA/n8n)

---

## 2. Cấu trúc Thư mục Mục tiêu

### Backend (`backend/src/main/java/com/kancrew/`)
```text
com.kancrew/
├── config/          # SecurityConfig, CorsConfig, RestClientConfig, JwtProperties
├── security/        # JwtService, JwtAuthFilter, ProjectAccessGuard (@PreAuthorize / custom evaluator)
├── common/          # GlobalExceptionHandler, ApiError, HealthController, BaseEntity
├── auth/            # Register, Login, Refresh, ForgotPassword, User entity
├── contacts/        # Personal Contacts (user_contacts), Crew Presets, Recent Collaborators
├── workspace/       # Workspace Dashboard, My Tasks, Notifications
├── project/         # Project CRUD, ProjectMember, Invitations, Webhooks (Zalo/Email)
├── board/           # Column CRUD, WIP Limit, Task/Card CRUD, Subtasks, Comments, Import (Trello/CSV)
├── ai/              # Story Breakdown (HITL), Hybrid Weekly Summary, Usage Logs, Rate Limiter
└── admin/           # System Overview Stats, AI Quota/Kill-switch, User Mgmt, Security Audit Log
```

### Frontend (`frontend/src/`)
```text
src/
├── lib/             # api.ts (Axios), utils.ts, importParsers.ts (Trello JSON / CSV)
├── store/           # Redux store, authSlice, boardSlice, notificationSlice
├── routes/          # AppRouter.tsx, ProtectedRoute, AdminRoute
├── components/      # UI primitives (Woody Button, Modal, Badge, Avatar)
└── features/
    ├── auth/        # Login, Register, InviteAcceptPage
    ├── workspace/   # Dashboard, MyTasks, ContactsPage (Danh bạ & Crew Presets)
    ├── board/       # KanbanBoard, Column, TaskCard, CardDetailModal, ImportModal, AiBreakdownModal, WeeklyReportModal
    └── admin/       # AdminDashboard, AiMonitoring, UserManagement, AuditLogs
```

---

## 3. Kiến trúc Phân quyền 2 tầng (Dual-Scope RBAC)

1. **Tầng 1 — Global Role (`users.system_role`):**
   - `SYSTEM_ADMIN`: Truy cập `/api/v1/admin/**` (thống kê hệ thống, quản lý user, AI quota/kill-switch, metadata project, Security Audit Log). **Không** có quyền mặc định đọc nội dung private board.
   - `STANDARD_USER`: Mọi người dùng thông thường; được tự do tạo Project mới (tự động trở thành `OWNER`).
2. **Tầng 2 — Project Role (`project_members.role`):**
   - `OWNER`: Toàn quyền trên project, cột/WIP, thành viên, cấu hình webhook/AI, chạy báo cáo tuần.
   - `MEMBER`: Tạo/sửa/kéo thả task, comment, gắn cờ `Blocked`, chạy AI chia task (nếu Owner cho phép).
   - `VIEWER`: Chỉ đọc Board, Card, Flow Metrics và Báo cáo tuần.

**Quy tắc bảo mật bắt buộc:**
- Mọi API dưới `/api/v1/projects/{projectId}/**` đi qua `ProjectAccessGuard` kiểm tra `project_members(project_id, user_id)` để chống **IDOR**.
- Xóa/hạ quyền `OWNER` dùng `SELECT ... FOR UPDATE` trong `@Transactional` để chặn race condition làm mất `OWNER` cuối cùng (**Last Owner Guard**).

---

## 4. Mô hình Cơ sở dữ liệu (PostgreSQL Core Tables)

| Bảng | Các cột trọng tâm |
| :--- | :--- |
| `users` | `id`, `username` (UNIQUE), `email` (UNIQUE), `password_hash`, `full_name`, `avatar_url`, `system_role`, `status` |
| `user_contacts` | `id`, `owner_user_id`, `contact_user_id` (nullable), `alias_name`, `email`, `username`, `default_role`, `group_name` |
| `projects` | `id`, `name`, `description`, `owner_id`, `ai_enabled`, `allow_member_ai`, `ai_monthly_quota`, `status` |
| `project_members` | `id`, `project_id`, `user_id`, `role` (`OWNER\|MEMBER\|VIEWER`), `joined_at` |
| `project_invitations` | `id`, `project_id`, `target_email`, `target_username`, `role`, `token_hash`, `status`, `expires_at` |
| `project_webhooks` | `id`, `project_id`, `name`, `provider` (`ZALO_BOT\|ZALO_OA\|GENERIC`), `webhook_url`, `events_json`, `is_active` |
| `columns` | `id`, `project_id`, `name`, `position`, `wip_limit` (nullable), `is_done_column` |
| `user_stories` | `id`, `project_id`, `title`, `description`, `acceptance_criteria`, `priority`, `created_by` |
| `tasks` | `id`, `project_id`, `column_id`, `story_id` (nullable), `assignee_id` (nullable), `title`, `description`, `priority`, `due_date`, `estimate_hours`, `position`, `is_blocked`, `blocked_reason`, `created_by_ai`, `moved_to_column_at` |
| `subtasks` / `comments` | `subtasks(id, task_id, title, is_completed, position)`; `comments(id, task_id, user_id, content, created_at)` |
| `ai_weekly_reports` | `id`, `project_id`, `period_start`, `period_end`, `deterministic_metrics_json`, `ai_summary_json`, `trigger_type`, `triggered_by` |
| `ai_usage_logs` | `id`, `project_id`, `user_id`, `feature`, `model`, `prompt_tokens`, `completion_tokens`, `estimated_cost_usd`, `latency_ms`, `status`, `error_code` |
| `notifications` | `id`, `user_id`, `type`, `title`, `body`, `link`, `is_read`, `created_at` |
| `activity_logs` & `security_audit_logs` | `activity_logs` (nghiệp vụ board, có `actor_type`); `security_audit_logs` (append-only sự kiện bảo mật) |

---

## 5. Kiến trúc AI Pipeline (LLM + JSON)
1. **Strict Structured Output:** Gửi `responseMimeType: "application/json"` + JSON Schema tới LLM, parse bằng Jackson và validate ràng buộc dữ liệu ở Java.
2. **Retry & Graceful Fallback:** Lỗi parse/schema → Retry tối đa 2 lần kèm lỗi cụ thể. Thất bại → AI 1 cho tạo task tay; AI 2 vẫn hiển thị đủ số liệu DB.
3. **Observability & Safety:** Timeout `25s`, ghi `ai_usage_logs`, Rate-limit theo user, Cooldown `15 phút` cho On-demand Weekly Report, Kill-switch toàn hệ thống & theo project.
