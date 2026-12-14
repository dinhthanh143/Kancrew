# Kancrew — Spec-Driven Production Roadmap

> **Mục đích:** Tài liệu đặc tả chi tiết (Spec-Driven Development) liệt kê **toàn bộ task** để đưa Kancrew từ bản **Draft UI + Schema/Seed** hiện tại lên **Ready for Production**.  
> **Nguyên tắc thực thi:** Mọi module đi theo thứ tự **UI Polish → Validation (FE + BE) → Backend API & DB → Security/Guardrails → Acceptance Criteria**.  
> **Lưu ý quan trọng:** Toàn bộ phần **Config / Secrets / Deploy Production** được gom vào **M9 — Bước cuối cùng**.

---

## Tổng quan Lộ trình Module

| Mã | Module | Phạm vi trọng tâm | Ưu tiên |
| :--- | :--- | :--- | :--- |
| **M0** | Foundation & Shared UX | API contract, Exception Handler, Toast, Skeleton, Error Boundary, A11y | P0 |
| **M1** | Auth, Session & OAuth | Polish UI, Validation, JWT + DB Refresh Token + **Token Family**, Google OAuth2, Rate Limit | P0 |
| **M2** | RBAC, Workspace, Contacts & Invite | `ProjectAccessGuard`, `LastOwnerGuard`, Project/Member CRUD, Crew Presets | P0 |
| **M3** | Kanban Board & Collaboration | Drag/Drop API + Optimistic UI, WIP, Blocked, Subtasks, `@mention`, My Tasks | P0 |
| **M4** | Flow Metrics & Import Wizard | Throughput/Cycle Time SQL, Trello JSON + CSV/XLSX parser thật, Bulk-insert | P1 |
| **M5** | AI & Agentic (LLM + JSON) | `LlmClientService`, Schema validation/Retry/Fallback, AI 1 HITL, AI 2 Hybrid + Cron, AI 3 Board Copilot (Chat + Tool-Calling HITL) | P1 |
| **M6** | Multi-Channel Notifications | In-App, Email SMTP templates, Zalo/n8n Webhook + SSRF Guard + Test Webhook | P1 |
| **M7** | System Admin & Audit | KPIs, AI Cost/Quota/Kill-Switch, User Mgmt, Metadata Oversight, Audit Log | P1 |
| **M8** | QA, Security & E2E Testing | Integration tests, IDOR/Concurrency tests, AI fallback test, Playwright 5 roles | P0 |
| **M9** | **Config, Secrets & Go-Live (Cuối cùng)** | Env vars, OAuth/LLM/SMTP keys, Docker, HTTPS/CORS/CSP, Backup & Smoke test | Final |

---

## M0 — Foundation & Shared UX (Nền tảng FE + BE)

- **Backend Specs:**
  - Chuẩn hóa response wrapper `ApiResponse<T>` và `PageResponse<T>`.
  - Xây dựng `GlobalExceptionHandler` (`@RestControllerAdvice`) trả mã lỗi chuẩn (`code`, `message`, `fieldErrors[]`, `traceId`, `timestamp`) — tuyệt đối không lộ stacktrace.
  - Bổ sung Flyway migration `V4__auth_tokens_and_hardening.sql` (bảng `refresh_tokens`, `password_reset_tokens`, `email_verification_tokens`, `oauth_accounts`, `webhook_delivery_logs`).
  - Bổ sung `BaseEntity` (`createdAt`, `updatedAt`) và JPA Auditing.
- **Frontend Specs:**
  - Global `ToastProvider` (thông báo thành công / cảnh báo / lỗi thống nhất theo Woody theme).
  - `ErrorBoundary` + trang `404 NotFound` / `403 Forbidden`.
  - Skeleton loading states & Empty states có hướng dẫn hành động rõ ràng.
  - Audit `frontend/src/lib/api.ts`: interceptor gắn `Authorization: Bearer`, tự động gọi `/auth/refresh` khi gặp `401`, queue các request đồng thời tránh gọi refresh trùng lặp.
  - Kiểm tra responsive (desktop, tablet, mobile) & keyboard focus states (`:focus-visible`).
- **Acceptance Criteria:**
  - Mọi lỗi validation BE map đúng vào từng field trên form FE.
  - Không còn `alert()` / `console.log()` rác; build & lint pass 0 error.

---

## M1 — Auth, Session Management & Google OAuth2

- **UI Polish (FE):**
  - Polish 4 trang `/login`, `/register`, `/forgot-password`, `/reset-password` theo Woody Board aesthetic (split layout: wood illustration/highlights + clean paper form, password show/hide toggle, password strength meter, loading spinner).
  - Xóa hoặc ẩn hoàn toàn **Demo Role Switcher** và nút quick-demo login khi chạy production (`import.meta.env.DEV` only).
  - Thêm nút **"Tiếp tục với Google"** chuẩn brand guideline + màn hình callback `/auth/google/callback`.
  - Thêm trang **Account / Profile Settings** (đổi mật khẩu, xem phiên đăng nhập đang hoạt động, đăng xuất khỏi thiết bị khác).
- **Validation (FE + BE):**
  - `username`: regex `^[a-z0-9._-]{3,30}$`, không chứa từ khóa hệ thống (`admin`, `root`, `system`, `support`), kiểm tra unique (trả lỗi rõ ràng không crash 500).
  - `email`: RFC format, normalize lowercase + trim.
  - `password`: tối thiểu 8 ký tự, có chữ hoa, chữ thường, số (FE báo real-time, BE validate `@Pattern` / custom validator).
  - Dùng Zod / React Hook Form (hoặc validator schema thống nhất) ở FE và Jakarta Bean Validation (`@Valid`) ở BE.
- **Backend Security & Token Architecture:**
  - **Access Token (JWT):** thời hạn ngắn (`15 phút`), ký HS256/RS256, chứa `sub`, `username`, `systemRole`, `jti`.
  - **Refresh Token lưu DB (`refresh_tokens`):**
    - Chỉ lưu **SHA-256 hash** của token trong DB (không lưu plaintext).
    - **Token Rotation:** mỗi lần `/api/v1/auth/refresh` cấp cặp token mới và đánh dấu token cũ `revoked_at`, `replaced_by_token_id`.
    - **Token Family & Reuse Detection:** gắn `family_id` cho mỗi lần đăng nhập; nếu một refresh token *đã bị revoke* được gửi lại → lập tức **revoke toàn bộ family**, ghi `security_audit_logs` (`TOKEN_REUSE_DETECTED`), bắt buộc đăng nhập lại.
    - Truyền Refresh Token qua **HttpOnly + Secure + SameSite=Lax Cookie** (tách khỏi `localStorage` để chống XSS).
    - Theo dõi `user_agent`, `ip_address`, `last_used_at` để hỗ trợ tính năng **Active Sessions**.
  - **Endpoints:**
    - `POST /api/v1/auth/register` (BCrypt strength 12, tự động accept invite nếu có `inviteToken`)
    - `POST /api/v1/auth/login` (email hoặc `@username`)
    - `POST /api/v1/auth/refresh` (rotation + reuse detection)
    - `POST /api/v1/auth/logout` (revoke current token) & `POST /api/v1/auth/logout-all` (revoke all sessions)
    - `GET /api/v1/auth/me` & `GET /api/v1/auth/sessions`
    - `POST /api/v1/auth/forgot-password` & `POST /api/v1/auth/reset-password` (token one-time, TTL 30m, chống enumeration luôn trả 200)
    - `POST /api/v1/auth/verify-email`
  - **Google OAuth2 (Đăng ký / Đăng nhập):**
    - Verify `id_token` / authorization code phía Backend (`oauth_accounts` bảng liên kết `provider='GOOGLE'`, `provider_user_id`).
    - Nếu email Google đã tồn tại → liên kết an toàn hoặc yêu cầu xác nhận.
    - Nếu user mới → tạo `users` và cho phép chọn `@username` ở bước onboarding.
  - **Chống Brute-force:** Rate limit trên `/login`, `/register`, `/forgot-password` (theo IP + identifier) + tạm khóa ngắn khi sai quá số lần.
- **Acceptance Criteria:**
  - Replay refresh token cũ phải revoke cả `family_id` và trả `401`.
  - Refresh token không bao giờ xuất hiện trong `localStorage` hay log.
  - Đăng nhập bằng `@username`, email hoặc Google đều tạo session nhất quán.

---

## M2 — Dual-Scope RBAC, Workspace, Contacts & Invitations

- **Backend Specs:**
  - `ProjectAccessGuard`: kiểm tra quyền trên mọi `/api/v1/projects/{projectId}/**` dựa vào `project_members(project_id, user_id)` — chặn triệt để **IDOR**.
  - `LastOwnerGuard`: dùng `SELECT ... FOR UPDATE` trong `@Transactional` khi đổi role hoặc xóa `OWNER`, cấm làm mất `OWNER` cuối cùng (bao gồm case 2 request đồng thời).
  - CRUD Project (Archive/Restore, Key Prefix validation, mặc định tạo bộ cột chuẩn).
  - Member Management & Invitation Flow:
    - Mời bằng chính xác **`@username`**, **`email`**, hoặc **Crew Preset** (1-click invite cả nhóm).
    - **Anti-enumeration:** không có API wildcard search toàn hệ thống user; trả phản hồi an toàn khi invite.
    - Token mời lưu `token_hash`, có TTL (7 ngày), trạng thái `PENDING | ACCEPTED | EXPIRED | REVOKED`.
  - Personal Contacts (`user_contacts`) CRUD + Recent Collaborators (chỉ lấy người đã từng chung project).
- **Frontend Specs:**
  - Nối dữ liệu thật cho `WorkspaceDashboardPage`, `ContactsPage`, `InviteAcceptPage`, tab `Members` của `ProjectSettingsPage`.
  - Validation inline cho mọi form (tên project, prefix 2–6 ký tự hoa, email, `@username`, Crew group name).
  - Confirm dialog rõ ràng khi xóa thành viên / archive project / rời project (hiển thị cảnh báo nếu là Last Owner).
- **Acceptance Criteria:**
  - User A không thuộc Project B gọi API Project B → `403/404`.
  - 2 thread đồng thời cùng hạ quyền 2 Owner cuối cùng → đúng 1 thành công, 1 bị từ chối `409 Conflict`.

---

## M3 — Kanban Board, Collaboration & My Tasks

- **Backend Specs:**
  - Columns API: CRUD, reorder (`position`), cập nhật `wip_limit` (nullable hoặc `> 0`), `is_done_column`.
  - Tasks API:
    - CRUD, tìm kiếm & lọc server-side (text, assignee `@username`, priority, overdue, blocked).
    - Endpoint move/reorder (`PATCH /tasks/{id}/move`): cập nhật `column_id`, `position`, `moved_to_column_at`, tự động set/clear `completed_at` khi vào/rời cột `Done`.
    - **Blocked Rule:** bắt buộc `blocked_reason` (min 5 ký tự) khi `is_blocked = true`.
  - Subtasks CRUD + reorder; Comments API parse **`@username`** và chỉ trigger notification cho thành viên thuộc project.
  - `activity_logs` tự động ghi các thao tác quan trọng (tạo, di chuyển, block, đổi assignee, AI tạo).
  - `GET /api/v1/my-tasks` tổng hợp task được giao xuyên suốt project (có filter + pagination).
- **Frontend Specs:**
  - Polish `KanbanBoardPage`, `TaskCardItem`, `CardDetailModal` (Markdown preview/edit an toàn chống XSS, inline title edit, quick add card).
  - `@dnd-kit` **Optimistic UI + Rollback** khi API trả lỗi + keyboard accessible move alternative (nút di chuyển cột cho a11y).
  - Nối dữ liệu thật cho `MyTasksPage` + URL query sync cho thanh Filter.
- **Acceptance Criteria:**
  - `VIEWER` bị khóa kéo thả/sửa ở cả FE và BE (`403`).
  - Kéo card sang cột `Done` cập nhật `completed_at`; rời cột `Done` xóa `completed_at`.
  - Bật `Blocked` không có lý do → lỗi validation ở cả FE & BE.

---

## M4 — Flow Metrics & Import Kanban Board Wizard

- **Backend Specs:**
  - `GET /api/v1/projects/{projectId}/metrics`: SQL tính chính xác Throughput theo tuần, Cycle Time trung bình theo cột, WIP Aging distribution.
  - `POST /api/v1/projects/{projectId}/import/preview` & `/import/commit`:
    - Validate file size (tối đa 5MB), MIME type, chống formula injection trong CSV/XLSX.
    - Trello `.json`: parse `lists` → Columns, `cards` → Tasks, `checklists` → Subtasks, `due` → Due Date.
    - CSV/XLSX: mapping động theo cột người dùng chọn, trả cảnh báo từng dòng thiếu/sai dữ liệu.
    - Commit chạy trong **1 `@Transactional`** duy nhất (rollback toàn bộ nếu lỗi nghiêm trọng).
- **Frontend Specs:**
  - Polish `FlowMetricsModal` (có thể nâng cấp thành tab/page riêng `/projects/:id/metrics` với date range filter & SVG/Recharts responsive).
  - Nâng cấp `ImportBoardModal` đọc file upload thật (drag-drop zone, progress bar, sửa inline dòng warning trước khi commit).
- **Acceptance Criteria:**
  - Import file Trello/CSV mẫu tạo đúng cột + task + subtask; file sai cấu trúc báo lỗi rõ theo từng dòng.

---

## M5 — AI & Agentic Pipeline (LLM + JSON)

- **Backend Specs:**
  - `LlmClientService` (Spring `RestClient`):
    - Timeout cứng `25s`, **Structured JSON Output** (`responseMimeType: "application/json"` + schema).
    - **Retry tối đa 2 lần** kèm feedback lỗi validation cụ thể.
    - **Graceful Fallback** khi hết quota / Kill-Switch ON / timeout / malformed JSON.
    - **Prompt Injection Defense:** lọc cứng `project_id`, bọc dữ liệu user trong delimiter rõ ràng.
    - Ghi `ai_usage_logs` đầy đủ (`prompt_tokens`, `completion_tokens`, `estimated_cost_usd`, `latency_ms`, `status`, `error_code`).
    - Check **Global Kill-Switch**, **Project AI toggle**, **Monthly Quota**, và **Per-user Rate Limit**.
  - **AI 1 — Story Breakdown (HITL):** API sinh mảng JSON đề xuất → FE Preview chỉnh sửa → API bulk-insert xác thực lại quyền & `column_id` thuộc đúng `project_id`.
  - **AI 2 — Hybrid Weekly Report:** SQL tính 100% số liệu deterministic (`completed`, `onTimeRate`, `overdue`, `blocked`, `cycleTime`); LLM chỉ phân tích nhận xét; lưu snapshot `ai_weekly_reports`; `@Scheduled` Cron đầu tuần + On-demand có **Cooldown 15 phút**.
  - **AI 3 — Board Copilot (Chat + Safe Tool-Calling HITL):**
    - Endpoint đề xuất: `POST /api/v1/projects/{projectId}/ai/copilot/propose` (trả JSON Action Proposal, **không** ghi DB) & `POST /api/v1/projects/{projectId}/ai/copilot/confirm` (thực thi action sau khi user duyệt).
    - Whitelist actions v1 (giới hạn an toàn): `CREATE_TASK`, `MOVE_TASK`, `ASSIGN_TASK`, `FLAG_BLOCKED` (bắt buộc `blocked_reason`), `QUERY_SUMMARY` (trả lời đọc-only từ dữ liệu project hiện tại). **Cấm** xóa project, đổi quyền thành viên hoặc sửa config hệ thống.
    - Ngữ cảnh gửi LLM chỉ gồm metadata tối thiểu của đúng `project_id` đó (tên cột, `@username` thành viên, mã task rút gọn); kiểm tra lại toàn bộ quyền `ProjectAccessGuard` & validation nghiệp vụ ở bước `/confirm`; ghi `activity_logs` (`actor_type = 'AI'`) và `ai_usage_logs`.
- **Frontend Specs:**
  - Nối `AiBreakdownModal` & `WeeklyReportModal` với API thật, hiển thị trạng thái fallback lịch sự khi AI tạm ngưng, hiển thị lịch sử các báo cáo tuần đã lưu.
  - Xây dựng **AI Copilot Drawer/Panel** bên phải `KanbanBoardPage`: ô nhập lệnh tự nhiên (vd: *"Tạo card URGENT cho @hoangnam..."*), hiển thị **thẻ Action Preview (HITL)** cho phép chỉnh sửa nhanh tiêu đề/priority/assignee/cột rồi bấm **Xác nhận** hoặc **Hủy** (ẩn/khóa thao tác ghi với `VIEWER`, vẫn cho phép `QUERY_SUMMARY` nếu được bật).
- **Acceptance Criteria:**
  - Giả lập LLM trả JSON rác → BE retry 2 lần rồi fallback (AI 1 cho tạo tay; AI 2 vẫn hiển thị đủ số liệu SQL; AI 3 báo không hiểu lệnh và giữ nguyên board).
  - AI 3 không bao giờ tự ý ghi DB khi chưa qua `/confirm`; user `VIEWER` gọi `/confirm` → `403 Forbidden`.
  - Bật Global Kill-Switch → mọi lời gọi AI bị chặn ngay tức thì (`503 AI_DISABLED`).

---

## M6 — Thông báo đa kênh (In-App + Email + Zalo Webhook)

- **Backend Specs:**
  - In-App Notifications API (`GET`, `PATCH /{id}/read`, `PATCH /read-all`) + polling nhẹ hoặc SSE.
  - Email Service (`JavaMailSender` + HTML templates tiếng Việt: Invite, Verify Email, Reset Password, Overdue Digest, Weekly Report).
  - Outgoing Webhook Service (`ZALO_BOT`, `ZALO_OA`, `N8N`, `GENERIC`):
    - **SSRF Protection:** chặn localhost / private IP ranges (`127.0.0.0/8`, `10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16`, `169.254.169.254`), chỉ cho phép `https://` ở production.
    - Ký HMAC header (`X-Kancrew-Signature`), ghi `webhook_delivery_logs`, retry backoff.
    - Endpoint `POST /projects/{projectId}/webhooks/{id}/test` gửi payload mẫu.
- **Frontend Specs:**
  - Polish Notification popover + trang danh sách thông báo đầy đủ + cấu hình bật/tắt sự kiện webhook + lịch sử gửi webhook trong `ProjectSettingsPage`.
- **Acceptance Criteria:**
  - Nhập webhook URL `http://127.0.0.1:8080/...` bị từ chối bởi SSRF guard.
  - Bấm "Test Webhook" trả status code thật & log delivery.

---

## M7 — System Admin Console & Observability

- **Backend Specs (`/api/v1/admin/**`, chỉ `SYSTEM_ADMIN`):**
  - Overview KPIs (Total Users, DAU/MAU, Total Projects, Total Tasks).
  - AI Monitoring (tokens, chi phí, tỉ lệ lỗi/timeout theo ngày & theo project), cập nhật quota & bật/tắt **Global Kill-Switch**.
  - User Management (search `@username`/`email`, `Suspend/Activate` đồng thời revoke toàn bộ refresh tokens của user bị khóa, cấp/thu hồi `SYSTEM_ADMIN`).
  - Project Oversight (**chỉ metadata**, tuyệt đối không trả nội dung private board/task), Archive project vi phạm.
  - Append-only `security_audit_logs` (pagination + filter theo action/actor/date).
  - Spring Actuator (`/actuator/health`, metrics) + structured JSON logging (mask password/token/API key).
- **Frontend Specs:**
  - Nối toàn bộ tab của `AdminDashboardPage` với API thật, bổ sung date filter, pagination & confirm dialog cho thao tác nhạy cảm (Kill-Switch, Suspend User, Archive Project).
- **Acceptance Criteria:**
  - User `STANDARD_USER` gọi `/api/v1/admin/**` → `403 Forbidden`.
  - Suspend user đang login → token family của user đó bị revoke ngay.

---

## M8 — Kiểm thử toàn diện & Security Audit

- **Backend Tests:**
  - Unit tests cho Auth, Token Family reuse detection, `LastOwnerGuard`, Blocked validation, AI Schema validation & fallback, SSRF validator.
  - Integration tests (Spring Boot Test + Testcontainers PostgreSQL hoặc test profile) cho Flyway migrations `V1`→`V4`, RBAC/IDOR matrix, concurrent Last Owner race test.
- **Frontend Tests & Quality:**
  - Component tests quan trọng (Form validation, TaskCard, AiBreakdown HITL).
  - E2E Playwright cho 5 roles: Guest/Invited, `VIEWER`, `MEMBER`, `OWNER`, `SYSTEM_ADMIN`.
  - Security checklist: không lưu secret/refresh token ở `localStorage`, sanitize Markdown, kiểm tra CORS/CSRF/Headers.
- **Acceptance Criteria:**
  - Backend: `mvn test` pass toàn bộ.
  - Frontend: `npm run build` + `npm run lint` + E2E smoke test pass.

---

## M9 — Production Config, Secrets & Go-Live *(Bước cuối cùng)*

> **Chỉ thực hiện sau khi hoàn tất M0 → M8.**

- **Secrets & Environment Variables (`.env.example` + Secret Manager):**
  - `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD` (managed PostgreSQL).
  - `JWT_SECRET` / cặp key RSA, `JWT_ACCESS_EXPIRATION_MS`, `JWT_REFRESH_EXPIRATION_MS`.
  - `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `GOOGLE_REDIRECT_URI`.
  - `AI_PROVIDER`, `AI_API_KEY`, `AI_MODEL`, `AI_TIMEOUT_SECONDS`.
  - `SMTP_HOST`, `SMTP_PORT`, `SMTP_USER`, `SMTP_PASSWORD`, `MAIL_FROM`.
  - `CORS_ALLOWED_ORIGINS`, `COOKIE_DOMAIN`, `COOKIE_SECURE=true`, `FRONTEND_URL`.
  - `WEBHOOK_SIGNING_SECRET`.
- **Container & Infrastructure:**
  - Viết `backend/Dockerfile` (multi-stage JRE 21 slim, non-root user) & `frontend/Dockerfile` (Nginx SPA fallback).
  - Cập nhật `docker-compose.prod.yml` / cấu hình PaaS (healthcheck, restart policy, resource limits).
  - Reverse Proxy HTTPS (TLS), security headers (`HSTS`, `X-Content-Type-Options`, `X-Frame-Options`, `CSP`).
- **Database & Launch:**
  - Verify Flyway migration sạch trên DB production mới (`ddl-auto: validate`).
  - Thiết lập lịch backup PostgreSQL tự động + hướng dẫn rollback.
  - Chạy **Production Smoke Test** (Register/Login/Google OAuth → Create Project → Drag Task → AI Breakdown → Weekly Report → Webhook → Admin Kill-Switch).
  - Cập nhật tài liệu bàn giao & báo cáo cuối kỳ.
