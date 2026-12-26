# Kancrew — Build Progress & Task Tracker

> **Lộ trình tổng thể:** `09/12/2026 – 15/01/2027` (6 Tuần)  
> **Spec chi tiết Production:** Xem [PRODUCTION_SPEC.md](./PRODUCTION_SPEC.md)  
> **Quy ước trạng thái:** `[ ]` Chưa làm | `[/]` Đang làm | `[x]` Hoàn thành

---

## Hoàn tất hiện tại (Draft UI + Data Structure)
- [x] **P0.1** Chốt đặc tả SRS (`Kancrew_SRS.docx`) & kế hoạch 6 tuần (`Kancrew_Quan_ly_du_an.xlsx`)
- [x] **P0.2** Khởi tạo Frontend (`frontend/`: Vite + React + TypeScript + Tailwind v4 + Redux Toolkit + Router + `@dnd-kit` + Axios)
- [x] **P0.3** Khởi tạo Backend (`backend/`: Java 21 + Spring Boot 3.4.1 + Maven + Security/JWT + JPA + Flyway + PostgreSQL)
- [x] **P0.4** Thiết lập `docker-compose.yml` (PostgreSQL 16) và `.gitignore`
- [x] **P0.5** Xây dựng bộ Harness `docs/harness/` (`HARNESS.md`, `STYLE.md`, `ARCHITECTURE.md`, `FEATURES.md`, `PROGRESS.md`, `PRODUCTION_SPEC.md`)
- [x] **P1.1** Flyway `V2__core_schema.sql` (17 bảng cốt lõi) & `V3__seed_sample_data.sql` (dữ liệu mẫu)
- [x] **DRAFT.1** TypeScript data structures (`types/kancrew.ts`), `mockData.ts`, Redux `kancrewSlice`
- [x] **DRAFT.2** Giao diện Draft Woody Theme cho tất cả các trang (Auth, Workspace, My Tasks, Contacts, Kanban Board + `@dnd-kit`, AI 1/2 modals, Flow Metrics, Import Wizard, Settings, System Admin) — `npm run build` & `npm run lint` pass

---

## M0 — Foundation & Shared UX
- [x] **M0.1** Backend: `ApiResponse<T>`, `PageResponse<T>`, `GlobalExceptionHandler` (no stacktrace leak), `BaseEntity` + JPA Auditing — [Spec](../implemented/M0.1-api-response-exception-handler.md)
- [x] **M0.2** Backend: Flyway `V4__auth_tokens_and_hardening.sql` (`refresh_tokens`, `password_reset_tokens`, `email_verification_tokens`, `oauth_accounts`, `webhook_delivery_logs`) — [Spec](../implemented/M0.2-flyway-v4-auth-hardening.md)
- [x] **M0.3** Frontend: `ToastProvider`, `ErrorBoundary`, trang `404` / `403`, Skeleton loading & Empty states — [Spec](../implemented/M0.3-frontend-toast-error-skeleton-empty.md)
- [x] **M0.4** Frontend: Axios interceptor tự refresh token khi `401` (có request queue) + Responsive & A11y audit — [Spec](../implemented/M0.4-axios-refresh-queue-responsive-a11y.md)

---

## M1 — Auth, Session Management & Google OAuth2
- [x] **M1.1** Polish UI `/login`, `/register`, `/forgot-password`, `/reset-password`, Profile/Active Sessions; ẩn Demo Role Switcher ở production — [Spec](../implemented/M1.1-auth-ui-polish-profile-sessions.md)
- [x] **M1.2** Validation FE + BE đồng bộ cho `username`, `email`, `password` (strength rules, reserved names, unique check) — [Spec](../implemented/M1.2-sync-validation-username-email-password.md)
- [x] **M1.3** Backend JWT Access Token (15m) + Refresh Token **lưu hash trong DB** + **Rotation** + **Token Family Reuse Detection** + HttpOnly Secure Cookie — [Spec](../implemented/M1.3-jwt-refresh-rotation-family-cookie.md)
- [x] **M1.4** Backend endpoints: `register`, `login`, `refresh`, `logout`, `logout-all`, `me`, `sessions`, `forgot-password`, `reset-password`, `verify-email` — [Spec](../implemented/M1.4-auth-endpoints-session-reset-verify.md)
- [x] **M1.5** Google OAuth2 đăng ký / đăng nhập (Backend verify token, bảng `oauth_accounts`, onboarding chọn `@username`) — [Spec](../implemented/M1.5-google-oauth2-onboarding.md)
- [x] **M1.6** Rate Limiting chống brute-force trên `/auth/**` & ghi `security_audit_logs` — [Spec](../implemented/M1.6-auth-rate-limit-lockout-audit.md)

---

## M2 — Dual-Scope RBAC, Workspace, Contacts & Invitations
- [x] **M2.1** `ProjectAccessGuard` kiểm tra `project_members` trên mọi `/api/v1/projects/{projectId}/**` (chống IDOR) — [Spec](../implemented/M2.1-project-access-guard-anti-idor.md)
- [x] **M2.2** `LastOwnerGuard` với `SELECT ... FOR UPDATE` trong `@Transactional` — [Spec](../implemented/M2.2-last-owner-guard-for-update.md)
- [x] **M2.3** Backend Project CRUD, Member Management, Invite Flow (`@username`/`email`/Crew Preset, token hash + TTL, anti-enumeration) — [Spec](../implemented/M2.3-project-crud-members-invitations.md)
- [x] **M2.4** Backend `user_contacts` CRUD & Recent Collaborators — [Spec](../implemented/M2.4-user-contacts-recent-collaborators.md)
- [x] **M2.5** Nối API thật & Validation FE cho `WorkspaceDashboardPage`, `ContactsPage`, `InviteAcceptPage`, tab `Members` — [Spec](../implemented/M2.5-fe-workspace-contacts-invite-members.md)

---

## M3 — Kanban Board, Collaboration & My Tasks
- [x] **M3.1** Backend Columns API (CRUD, reorder, WIP Limit, `is_done_column`) — [Spec](../implemented/M3.1-board-columns-api.md)
- [x] **M3.2** Backend Tasks API (CRUD, filter/search, move/reorder, `moved_to_column_at`, `completed_at`, bắt buộc `blocked_reason`) — [Spec](../implemented/M3.2-board-tasks-api.md)
- [x] **M3.3** Backend Subtasks, Comments `@mention` parser, `activity_logs` & `GET /api/v1/my-tasks` — [Spec](../implemented/M3.3-subtasks-comments-activity-mytasks.md)
- [x] **M3.4** Polish FE Kanban Board: Optimistic UI + rollback, keyboard move alternative, Markdown XSS-safe, URL query filter sync, nối API thật — [Spec](../implemented/M3.4-fe-kanban-board-polish.md)

---

## M4 — Flow Metrics & Import Kanban Board Wizard
- [x] **M4.1** Backend SQL Flow Metrics (Throughput theo tuần, Cycle Time theo cột, WIP Aging) — [Spec](../implemented/M4.1-backend-sql-flow-metrics.md)
- [x] **M4.2** Backend Import API (`/preview` & `/commit` trong 1 `@Transactional`): Trello `.json`, `.csv/.xlsx`, file size/MIME/formula-injection guard — [Spec](../implemented/M4.2-backend-import-trello-csv-xlsx.md)
- [x] **M4.3** FE: Nâng cấp `FlowMetricsModal` & `ImportBoardModal` đọc file upload thật, sửa inline lỗi trước khi commit — [Spec](../implemented/M4.3-fe-flow-metrics-import-wizard.md)

---

## M5 — AI & Agentic Pipeline (LLM + JSON)
- [x] **M5.1** `LlmClientService`: Structured JSON Schema, timeout 25s, retry 2x, Graceful Fallback, Prompt Injection delimiter, `ai_usage_logs`, Rate Limit, Kill-Switch check — [Spec](../implemented/M5.1-llm-client-service-guardrails.md)
- [x] **M5.2** AI 1 — Story Breakdown Backend + nối `AiBreakdownModal` (HITL Preview → bulk-insert) — [Spec](../implemented/M5.2-ai1-story-breakdown-hitl.md)
- [x] **M5.3** AI 2 — Hybrid Weekly Report (SQL deterministic + LLM summary), Cron đầu tuần, On-demand Cooldown 15m, nối `WeeklyReportModal` — [Spec](../implemented/M5.3-ai2-hybrid-weekly-report.md)
- [x] **M5.4** AI 3 — Board Copilot (Chat Drawer trên `KanbanBoardPage` + BE `/ai/copilot/propose` & `/confirm` với whitelist `CREATE_TASK`, `MOVE_TASK`, `ASSIGN_TASK`, `FLAG_BLOCKED`, `QUERY_SUMMARY` + HITL Action Preview & RBAC check) — [Spec](../implemented/M5.4-ai3-board-copilot-hitl.md)

---

## M6 — Thông báo đa kênh (In-App + Email + Zalo Webhook)
- [x] **M6.1** Backend In-App Notifications API + FE Notification popover & danh sách — [Spec](../implemented/M6.1-in-app-notifications.md)
- [x] **M6.2** Email Service (`JavaMailSender` + templates: Invite, Verify, Reset Password, Overdue, Weekly Report) — [Spec](../implemented/M6.2-email-service-templates.md)
- [x] **M6.3** Outgoing Webhook (`ZALO_BOT`, `ZALO_OA`, `N8N`, `GENERIC`) + SSRF Guard + HMAC signature + Retry + Test Webhook endpoint & UI — [Spec](../implemented/M6.3-outgoing-webhook-ssrf-hmac.md)

---

## M7 — System Admin Console & Observability
- [x] **M7.1** Backend `/api/v1/admin/**` (Overview KPIs, AI logs/cost/quota/Kill-Switch, User Suspend/Activate + revoke sessions, Metadata-only Project Oversight, Audit Log) — [Spec](../implemented/M7.1-admin-console-backend-api.md)
- [x] **M7.2** Nối FE `AdminDashboardPage` với API thật + pagination, date filter, confirm dialog — [Spec](../implemented/M7.2-fe-admin-dashboard-api.md)
- [x] **M7.3** Spring Actuator health/metrics & structured JSON logging (mask secrets/tokens) — [Spec](../implemented/M7.3-actuator-metrics-json-logging.md)

---

## M8 — Kiểm thử toàn diện & Security Audit
- [x] **M8.1** Backend Unit & Integration Tests: Auth, Token Family reuse, RBAC/IDOR, Last Owner concurrency, AI JSON fallback, SSRF guard — [Spec](../implemented/M8.1-backend-security-integration-tests.md)
- [ ] **M8.2** Frontend Tests & E2E Playwright cho 5 roles (Guest, `VIEWER`, `MEMBER`, `OWNER`, `SYSTEM_ADMIN`)
- [ ] **M8.3** Security & A11y Audit cuối cùng (cookies/storage, XSS, CORS, keyboard nav)

---

## M9 — Config, Secrets & Go-Live *(Bước cuối cùng)*
- [ ] **M9.1** Tạo `.env.example` & cấu hình toàn bộ secrets (DB, JWT keys, Google OAuth, LLM API Key, SMTP, Webhook secret, CORS/Cookie)
- [ ] **M9.2** `backend/Dockerfile`, `frontend/Dockerfile`, `docker-compose.prod.yml` & Reverse Proxy HTTPS/CSP headers
- [ ] **M9.3** Chạy Flyway migration trên DB production, cấu hình backup & thực hiện Smoke Test toàn luồng
- [ ] **M9.4** Hoàn thiện tài liệu bàn giao & báo cáo đề tài (`15/01/2027`)
