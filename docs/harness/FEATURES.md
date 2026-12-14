# Kancrew — Functional Specification & Role Flows

> Tài liệu này tổng hợp đầy đủ các tính năng từ **SRS v1.0** và các phần **mở rộng mới** đã thống nhất (`@username`, Danh bạ cá nhân & Crew Presets, Email + Zalo Webhook, Import Kanban Board).

---

## 1. Hành trình End-to-End theo từng Role

### Flow 1: Guest / Người được mời (Invited User)
1. Nhận link mời qua **Email** hoặc thông báo in-app (khi được mời bằng `@username` hoặc `email`).
2. Nếu **chưa có tài khoản**: Vào trang Đăng ký (nhập `username`, `fullName`, `password` — email tự điền từ token) → Hệ thống tạo tài khoản và tự động join vào đúng Project với đúng Role.
3. Nếu **đã có tài khoản**: Đăng nhập → Nhấn **Accept** lời mời → Chuyển thẳng vào Project Board.

### Flow 2: `VIEWER` (Chỉ xem trong Project)
- Vào **Workspace Dashboard** → Chọn Project có badge `VIEWER`.
- Xem bảng Kanban gỗ, dùng thanh **Search & Filter** (lọc theo `@username`, Priority, Overdue, Blocked).
- Mở **Card Detail** xem mô tả, subtasks, comments, Activity Log.
- Xem **Flow Metrics** (Throughput, Cycle Time) và **AI Weekly Reports** đã lưu.
- *Bị chặn:* Kéo thả card, tạo/sửa/xóa task, sửa cột, chạy AI, mời thành viên.

### Flow 3: `MEMBER` (Thành viên thực thi)
- Xem việc được giao trên toàn hệ thống tại trang **My Tasks** (lọc theo hạn/ưu tiên/Blocked).
- Vào Project Board → Tạo card mới, kéo thả card qua các cột (thấy cảnh báo nếu cột chạm/vượt **WIP Limit**).
- Cập nhật chi tiết card: check Subtask, đặt deadline, **gắn cờ `Blocked` + lý do bắt buộc**, bình luận **`@username`**.
- *(Nếu Owner bật cho phép)*: Chạy **AI 1 (Chia User Story thành Task)** → Sửa trên bảng Preview → Lưu vào cột đầu tiên.

### Flow 4: `OWNER` (Chủ Project / Quản lý Kanban)
- Tạo Project mới (chọn template cột mặc định) **HOẶC** dùng **Import Board Wizard** (nhập từ **Trello JSON** hoặc **CSV/Excel**).
- Tùy chỉnh cột (`Backlog -> To Do -> Doing -> Review -> Done`), đặt **WIP Limit** cho từng cột, đánh dấu cột `Done`.
- Mở tab **Thành viên**: Mời nhanh qua **`@username`**, **`email`**, hoặc chọn từ **Danh bạ cá nhân / Mời cả nhóm (Crew Preset)**; đổi role (`OWNER` / `MEMBER` / `VIEWER`), xóa thành viên (có Last Owner Guard).
- Mở **Cài đặt thông báo**: Bật thông báo **Email** và cấu hình **Webhook (Zalo Bot / Zalo OA / n8n / Generic JSON)** cho các sự kiện *Task quá hạn, Task Blocked, Báo cáo tuần mới*.
- Quản lý **User Stories** → Bấm **AI Suggest Tasks** (duyệt qua HITL Preview).
- Xem & chạy **AI 2 (Tóm tắt tiến độ tuần & Cảnh báo task trễ)** bất kỳ lúc nào (On-demand có Cooldown) hoặc nhận tự động đầu tuần qua Cron + Email/Zalo Webhook.

### Flow 5: `SYSTEM_ADMIN` (Quản trị hệ thống)
- Đăng nhập vào `/admin` → Xem **System Overview** (Tổng User, DAU/MAU, Tổng Project, Tổng Task).
- Mở **AI Monitoring**: Xem token tiêu thụ, chi phí ước tính, tỉ lệ lỗi JSON/timeout; điều chỉnh **Quota theo Project** hoặc bật **Kill-switch** tắt AI khẩn cấp.
- Mở **User Management**: Tìm kiếm user theo `@username`/`email`, khóa/mở khóa tài khoản (`Suspend/Activate`), cấp/thu hồi quyền `SYSTEM_ADMIN`.
- Mở **Project Oversight & Security Audit Log**: Xem danh sách project ở mức **metadata**, Archive project vi phạm, tra cứu nhật ký bảo mật (đổi quyền, xóa project, khóa tài khoản).

---

## 2. Danh sách Module Chức năng Chi tiết

### Module A: Auth, `@username` & Danh bạ cá nhân (Crew Contacts)
- Đăng ký / Đăng nhập / Refresh Token / Quên mật khẩu (JWT).
- Mỗi tài khoản bắt buộc có `username` duy nhất (`a-z0-9._-`, 3–30 ký tự) dùng cho toàn bộ thao tác nội bộ (`@mention`, Assign, Invite).
- **Danh bạ cá nhân (`user_contacts`):**
  - Tự động gợi ý **Cộng tác viên cũ** (những người đã từng chung project) khi gõ ở ô Invite.
  - Quản lý danh bạ riêng: Lưu `@username` / `email`, tên gợi nhớ, vai trò mặc định và gom thành **Nhóm mẫu (Crew Presets)** để **Mời cả nhóm chỉ với 1 click**.

### Module B: Bảng Kanban Woody Chuẩn Flow
- Cột tùy chỉnh (CRUD, kéo thả sắp xếp cột, đánh dấu cột `Done`).
- **WIP Limit:** Hiển thị `current / limit`, cảnh báo màu vàng khi chạm ngưỡng, đỏ khi vượt ngưỡng.
- **Drag & Drop:** Kéo thả card mượt mà với `@dnd-kit` + Optimistic UI.
- **Card Detail:** Markdown description, Assignee (`@username`), Priority (`LOW|MEDIUM|HIGH|URGENT`), Due Date, Subtasks, Comments (`@mention`), Activity Log.
- **Blocked & Card Aging:** Cờ `Blocked` bắt buộc nhập lý do; badge `Aging` đếm số ngày card nằm yên ở cột hiện tại.
- **Flow Metrics:** Biểu đồ Throughput theo tuần & Cycle Time trung bình.

### Module C: Import Kanban Board (Trello JSON + CSV/Excel)
- **Wizard 3 bước:**
  1. **Chọn nguồn & Upload:** Hỗ trợ `.json` (export trực tiếp từ Trello) hoặc `.csv` / `.xlsx` (file bảng tính như mẫu quản lý dự án).
  2. **Mapping & Preview (HITL):**
     - Với Trello JSON: Tự động map `lists` → Columns, `cards` → Tasks, `checklists` → Subtasks, `due` → Due Date.
     - Với CSV/XLSX: User chọn cột tương ứng (*Tên task, Cột trạng thái, Hạn chót, Độ ưu tiên, Mô tả*).
     - Hiển thị bảng Preview + cảnh báo dòng thiếu dữ liệu.
  3. **Commit:** Bulk-insert toàn bộ Columns + Tasks vào DB trong 1 `@Transactional`.

### Module D: Thông báo đa kênh (In-App + Email + Zalo Webhook)
- **In-App Notification Center:** Chuông thông báo real-time/polling trong app.
- **Email (SMTP):** Gửi invite link, cảnh báo task trễ cá nhân, báo cáo tuần.
- **Outgoing Webhook (Tương thích Zalo Bot / Zalo OA / n8n / Slack):**
  - Owner cấu hình `webhook_url` cho project + chọn sự kiện kích hoạt (`TASK_OVERDUE`, `TASK_BLOCKED`, `WEEKLY_REPORT_READY`).
  - Có nút **"Test Webhook"** gửi thử payload JSON chuẩn ngay trên UI.

### Module E: 3 Tính năng AI & Agentic (LLM + JSON)
1. **AI 1 — Chia User Story thành Task:** Input User Story + ngữ cảnh → LLM trả JSON mảng tasks → **HITL Preview Modal** (tick chọn, sửa inline, chọn cột, gán `@username`) → Confirm bulk-insert.
2. **AI 2 — Tóm tắt tiến độ tuần & Cảnh báo task trễ:** SQL tính chính xác số liệu & lọc `late_tasks` / `at_risk_tasks` → LLM phân tích JSON (`executive_summary`, `bottlenecks`, `late_alerts`, `next_week_focus`) → Lưu snapshot `ai_weekly_reports` (Cron đầu tuần + On-demand) → Gửi tóm tắt qua Email/Zalo Webhook nếu bật.
3. **AI 3 — Board Copilot (Chat + Safe Tool-Calling HITL):** Khung chat drawer trên bảng Kanban nhận lệnh tự nhiên → LLM trả JSON Action Proposal (whitelist: `CREATE_TASK`, `MOVE_TASK`, `ASSIGN_TASK`, `FLAG_BLOCKED`, `QUERY_SUMMARY`) → Hiện thẻ xác nhận HITL cho chỉnh sửa nhanh → User bấm Xác nhận mới thực thi qua Service layer có kiểm tra RBAC (`ProjectAccessGuard`).

### Module F: System Admin Console
- System Overview Stats, AI Usage/Cost/Quota & Kill-switch, User Management, Project Metadata Oversight & Security Audit Log.
