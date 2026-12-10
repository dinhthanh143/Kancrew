# Kancrew — Build Progress & Task Tracker

> **Lộ trình tổng thể:** `09/12/2026 – 15/01/2027` (6 Tuần)  
> **Quy ước trạng thái:** `[ ]` Chưa làm | `[/]` Đang làm | `[x]` Hoàn thành

---

## Phase 0: Khởi tạo Môi trường & Tài liệu (Hoàn tất)
- [x] **P0.1** Chốt đặc tả SRS (`Kancrew_SRS.docx`) & kế hoạch 6 tuần (`Kancrew_Quan_ly_du_an.xlsx`)
- [x] **P0.2** Khởi tạo Frontend (`frontend/`: Vite + React + TypeScript + Tailwind v4 + Redux Toolkit + Router + `@dnd-kit` + Axios) & verify `npm run build`
- [x] **P0.3** Khởi tạo Backend (`backend/`: Java 21 + Spring Boot 3.4.1 + Maven + Security/JWT + JPA + Flyway + PostgreSQL) & verify `mvn compile`
- [x] **P0.4** Thiết lập `docker-compose.yml` (PostgreSQL 16) và `.gitignore`
- [x] **P0.5** Xây dựng bộ Harness `docs/harness/` (`HARNESS.md`, `STYLE.md`, `ARCHITECTURE.md`, `FEATURES.md`, `PROGRESS.md`)

---

## Phase 1: Nền tảng DB, Auth (`@username`) & Dual-Scope RBAC (Tuần 1–2)
- [ ] **P1.1** Viết Flyway migration `V2__core_schema.sql` cho toàn bộ các bảng cốt lõi (`users` có `username`, `projects`, `project_members`, `project_invitations`, `user_contacts`, `project_webhooks`, `columns`, `user_stories`, `tasks`, `subtasks`, `comments`, `ai_weekly_reports`, `ai_usage_logs`, `notifications`, `activity_logs`, `security_audit_logs`)
- [ ] **P1.2** Xây dựng Backend Auth API (`/api/v1/auth/register`, `/login`, `/refresh`, `/me`) với JWT + BCrypt + validate `username`
- [ ] **P1.3** Xây dựng `ProjectAccessGuard` (kiểm tra `OWNER / MEMBER / VIEWER`) & `LastOwnerGuard` (`SELECT ... FOR UPDATE`)
- [ ] **P1.4** Xây dựng CRUD Project, Quản lý Thành viên & Luồng Invite (`@username` + `email` + Accept Token)
- [ ] **P1.5** Xây dựng **Danh bạ cá nhân & Crew Presets** (`user_contacts`, Recent Collaborators, mời nhanh cả nhóm)
- [ ] **P1.6** Xây dựng Frontend **Woody Theme** (`STYLE.md` + wood texture) + trang Login/Register + InviteAcceptPage + Workspace Dashboard + ContactsPage

---

## Phase 2: Bảng Kanban Woody Chuẩn Flow & Import Board (Tuần 3)
- [ ] **P2.1** Backend API Cột Kanban (CRUD cột, reorder, WIP Limit, `is_done_column`)
- [ ] **P2.2** Backend API Task/Card (CRUD, kéo thả cập nhật `column_id`/`position`/`moved_to_column_at`, cờ `Blocked` + lý do, Subtasks, Comments `@mention`, Activity Log)
- [ ] **P2.3** Backend API **My Tasks** & **Flow Metrics** (Throughput, Cycle Time)
- [ ] **P2.4** Frontend **Kanban Board** với `@dnd-kit` (Optimistic UI, cảnh báo WIP Limit, badge Card Aging & Blocked, Card Detail Modal, thanh Search & Filter)
- [ ] **P2.5** Xây dựng **Import Kanban Board Wizard** (Trello JSON + CSV/XLSX parser, màn hình Mapping & Preview HITL, bulk-insert API)

---

## Phase 3: AI & Agentic (LLM + JSON) & Thông báo Email/Zalo (Tuần 4–5)
- [ ] **P3.1** Xây dựng `LlmClientService` (RestClient gọi Gemini/OpenAI với Structured JSON Schema, Timeout 25s, Retry 2 lần, ghi `ai_usage_logs`, Rate Limit)
- [ ] **P3.2** Xây dựng **AI 1: Chia User Story thành Task** (Backend + Frontend **HITL Preview Modal** cho phép tick chọn, sửa inline, gán `@username` rồi mới lưu)
- [ ] **P3.3** Xây dựng **AI 2: Tóm tắt tiến độ tuần & Cảnh báo task trễ** (Hybrid Deterministic SQL + LLM Reasoning, lưu `ai_weekly_reports`, Cron đầu tuần + On-demand có Cooldown + Graceful Fallback)
- [ ] **P3.4** Xây dựng hệ thống Thông báo đa kênh: In-App Notification Center + **Email (SMTP)** + **Outgoing Webhook JSON** (Zalo Bot/OA/n8n + nút Test Webhook)

---

## Phase 4: System Admin Console, Kiểm thử & Go-Live (Tuần 5–6)
- [ ] **P4.1** Backend & Frontend **System Admin Console** (`/admin`: Overview Stats, AI Usage/Cost/Quota, **Kill-switch**, User Management, Project Metadata Oversight & Security Audit Log)
- [ ] **P4.2** Kiểm thử toàn diện: RBAC/IDOR tests, Last Owner race condition, AI JSON malformed fallback, Import Trello/CSV, E2E luồng 5 roles
- [ ] **P4.3** Hoàn thiện cấu hình Deploy Production (`Dockerfile` / env) & cập nhật báo cáo đề tài cuối kỳ (`15/01/2027`)
