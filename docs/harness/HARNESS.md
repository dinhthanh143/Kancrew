# Kancrew — Project Harness (Điều phối chính)

> **Mục tiêu:** Tài liệu điều phối trung tâm cho dự án **Kancrew** (Team Kanban Board chuẩn Production-Ready tích hợp AI & Agentic). Mọi thành viên hoặc AI agent khi tham gia phát triển cần đọc file này trước khi sửa code.

---

## 1. Thông tin Dự án
- **Tên dự án:** Kancrew — Bảng Kanban nhóm tích hợp AI & Agentic
- **Tác giả:** Đinh Đình Thành | **Mentor:** Ngọ Văn Quý
- **Thời gian:** `09/12/2026 – 15/01/2027` (6 tuần)
- **Repository:** https://github.com/dinhthanh143/Kancrew

---

## 2. Bản đồ Tài liệu Harness (`docs/harness/`)

| File | Vai trò | Khi nào cần đọc |
| :--- | :--- | :--- |
| [HARNESS.md](./HARNESS.md) | Điều phối chính, quy tắc làm việc & guardrails | Bắt đầu session mới / trước khi code |
| [STYLE.md](./STYLE.md) | Hệ thống thiết kế **Nâu vàng Woody + Wood Texture** | Khi dựng UI, component, CSS/Tailwind |
| [ARCHITECTURE.md](./ARCHITECTURE.md) | Kiến trúc FE/BE, Dual-Scope RBAC, ERD & AI Pipeline | Khi thiết kế DB, API, Auth, Security, AI |
| [FEATURES.md](./FEATURES.md) | Đặc tả tính năng & Flow theo từng Role (SRS + Mở rộng) | Khi implement nghiệp vụ & kiểm thử |
| [PROGRESS.md](./PROGRESS.md) | Tiến độ xây dựng & danh sách Task theo từng giai đoạn | Trước & sau mỗi task để cập nhật trạng thái |
| [PRODUCTION_SPEC.md](./PRODUCTION_SPEC.md) | Spec-Driven roadmap từ Draft lên Ready for Production (M0 → M9) | Khi chạy loop implement từng module |

---

## 3. Quy trình Làm việc Chuẩn (Execution Loop)
1. **Đọc trạng thái:** Mở `PROGRESS.md` để xác định task tiếp theo đang `[/]` hoặc `[ ]`.
2. **Đối chiếu đặc tả:** Kiểm tra yêu cầu nghiệp vụ trong `FEATURES.md`, schema/API trong `ARCHITECTURE.md`, và UI tokens trong `STYLE.md`.
3. **Implement theo chuẩn:**
   - **Backend (Java 21 / Spring Boot 3.4):** Controller mỏng → Service (`@Transactional`) → Repository (JPA). Mọi schema mới phải đi qua Flyway migration (`V{N}__*.sql`), tuyệt đối không dùng `ddl-auto: update`.
   - **Frontend (React + TypeScript + Tailwind v4):** Chia theo feature (`features/auth`, `features/workspace`, `features/board`, `features/contacts`, `features/admin`). Dùng Redux Toolkit cho auth/global state và `@dnd-kit` cho Kanban drag & drop.
4. **Kiểm chứng (Verify):**
   - Backend: `cd backend; mvn test` (hoặc `mvn compile`).
   - Frontend: `cd frontend; npm run build`.
5. **Cập nhật Harness:** Đánh dấu `[x]` trong `PROGRESS.md` và ghi chú nếu có thay đổi thiết kế.

---

## 4. Non-Negotiable Guardrails (Luật bất di bất dịch)
1. **Dual-Scope RBAC bắt buộc ở Backend:** Mọi endpoint thuộc `/projects/{projectId}/**` phải kiểm tra quyền qua `project_members(project_id, user_id)`. Không bao giờ chỉ check ở Frontend.
2. **Bảo vệ `OWNER` cuối cùng (Last Owner Guard):** Cấm `OWNER` cuối cùng tự rời project hoặc tự hạ quyền; kiểm tra bằng `SELECT ... FOR UPDATE` trong transaction.
3. **Chống lộ dữ liệu người dùng (Anti-Enumeration & Privacy):**
   - Không mở API search wildcard toàn bộ user trên hệ thống. Invite dùng **chính xác `@username`**, `email`, hoặc chọn từ **Danh bạ cá nhân (`user_contacts`)**.
   - `SYSTEM_ADMIN` chỉ xem aggregate metrics & metadata, **không** đọc nội dung private board/task.
4. **AI An toàn (LLM + JSON):**
   - Mọi output từ LLM phải đi qua **JSON Schema Validation** + **Retry (1–2 lần)** + **Graceful Fallback**.
   - **AI Chia Task** bắt buộc qua bước **Human-in-the-loop (HITL) Preview** trước khi ghi DB.
   - **AI Báo cáo tuần** bắt buộc dùng **Hybrid** (SQL tính số liệu chính xác 100%, LLM chỉ phân tích nhận xét).
   - Pipeline AI phải lọc cứng `project_id` và bọc nội dung user trong delimiter chống Prompt Injection.
