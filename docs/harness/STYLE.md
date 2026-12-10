# Kancrew — Design System & Style Guide (Woody Board)

> **Tinh thần thiết kế:** *"Warm Wooden Kanban Board"* — Mang lại cảm giác như một **bảng gỗ sồi / bảng ghim ấm áp** ngoài đời thực, nơi các thẻ giấy màu kem được sắp xếp gọn gàng, độ tương phản cao, dịu mắt khi làm việc lâu và hiện đại (không sến, không tối u ám).

---

## 1. Bảng màu (Color Palette)

### Nền & Bề mặt (Woody Surfaces)
| Token | Hex | Vai trò |
| :--- | :--- | :--- |
| `--wood-canvas` | `#EFE6D5` | Nền chính của Kanban Board (gỗ sồi sáng ấm) |
| `--wood-frame` | `#DFD0B8` | Khung cột Kanban / Sidebar gỗ nhạt |
| `--wood-border` | `#CBB697` | Viền cột, đường phân cách vân gỗ |
| `--wood-header` | `#3E2723` | Thanh Topbar / Header gỗ óc chó sậm |
| `--card-paper` | `#FFFDF8` | Nền thẻ Task (giấy kem ấm, sạch sẽ) |
| `--card-border` | `#E6DAC6` | Viền thẻ Task |
| `--card-hover` | `#FAF5EB` | Trạng thái hover của thẻ |

### Chữ (Typography Colors)
| Token | Hex | Vai trò |
| :--- | :--- | :--- |
| `--ink-primary` | `#2C1E16` | Tiêu đề, nội dung chính (Nâu Espresso đậm, độ tương phản > 10:1 trên nền giấy) |
| `--ink-secondary` | `#6B5848` | Mô tả phụ, metadata, timestamp |
| `--ink-muted` | `#9A8674` | Placeholder, nhãn phụ |
| `--ink-on-wood` | `#FDF8F0` | Chữ trên thanh Topbar gỗ sậm (`#3E2723`) |

### Màu nhấn & Trạng thái (Accents & Semantic)
| Token | Hex | Vai trò |
| :--- | :--- | :--- |
| `--accent-amber` | `#D97706` | Nút hành động chính (Primary CTA), điểm nhấn AI |
| `--accent-amber-hover` | `#B45309` | Hover nút chính |
| `--accent-gold-soft` | `#FEF3C7` | Nền badge AI / Highlight nhẹ |
| `--status-done` | `#3F6212` | Xanh rêu tự nhiên — Hoàn thành / Hợp lệ |
| `--status-wip-warn` | `#D97706` | Vàng hổ phách — Chạm ngưỡng WIP Limit |
| `--status-danger` | `#B91C1C` | Đỏ đất nung — `Blocked`, `Overdue`, Vượt WIP Limit |
| `--status-danger-bg` | `#FEF2F2` | Nền nhẹ cho card bị `Blocked` |

---

## 2. Wood Texture & Cảm giác "Board" (Mimic Wood)

Để tạo cảm giác **bảng gỗ thật** mà không làm rối chữ trên thẻ Task:
1. **Chỉ áp dụng Texture lên Board Canvas & Sidebar/Frame**, **tuyệt đối giữ nền Card (`#FFFDF8`) phẳng, sạch** để đọc chữ rõ nét.
2. **Kỹ thuật tạo vân gỗ nhẹ (CSS + Inline SVG Noise/Grain):**
   - Dùng lớp phủ `repeating-linear-gradient` góc nghiêng nhẹ (`88deg` / `90deg`) kết hợp độ mờ rất thấp (`opacity: 0.04 – 0.07`) để mô phỏng thớ gỗ sồi tự nhiên.
   - Thêm một lớp SVG fractalNoise siêu mịn (`opacity: 0.03`) tạo cảm giác bề mặt vật liệu tự nhiên (matte wood / cork).

```css
/* Utility class gợi ý trong frontend/src/index.css */
.bg-wood-board {
  background-color: #EFE6D5;
  background-image:
    repeating-linear-gradient(
      92deg,
      rgba(139, 94, 52, 0.03) 0px,
      rgba(139, 94, 52, 0.03) 2px,
      transparent 2px,
      transparent 14px
    ),
    radial-gradient(circle at 20% 20%, rgba(255, 253, 248, 0.35), transparent 60%);
}

.wood-column {
  background-color: rgba(223, 208, 184, 0.72);
  border: 1px solid #CBB697;
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.45), 0 2px 6px rgba(44, 30, 22, 0.08);
}

.wood-card {
  background-color: #FFFDF8;
  border: 1px solid #E6DAC6;
  box-shadow: 0 2px 4px rgba(44, 30, 22, 0.08), 0 1px 1px rgba(44, 30, 22, 0.05);
}
```

---

## 3. Typography & Spacing
- **Font chính:** `'Inter', 'Segoe UI', system-ui, sans-serif` (hỗ trợ tiếng Việt chuẩn, sắc nét).
- **Font số liệu / mã task / JSON:** `'JetBrains Mono', 'Consolas', monospace` (dùng cho mã `T-01`, bộ đếm `WIP 3/3`, token AI).
- **Bo góc (Radius):**
  - Cột Kanban: `rounded-xl` (`12px`)
  - Card Task: `rounded-lg` (`8px`) — cảm giác như thẻ giấy cắt gọn
  - Nút & Input: `rounded-lg` (`8px`)

---

## 4. Quy chuẩn Hiển thị Đặc thù Kanban
1. **Header Cột & WIP Limit:**
   - Bình thường: `3 / 5` (chữ nâu xám).
   - Chạm ngưỡng (`3 / 3`): viền header chuyển vàng hổ phách (`#D97706`).
   - Vượt ngưỡng (`4 / 3`): header nhấp nháy nhẹ hoặc nền đỏ nhạt (`#FEE2E2`) kèm icon cảnh báo.
2. **Card Indicators:**
   - **Priority:** Thanh dọc mảnh `3px` bên trái card (Urgent: Đỏ `#B91C1C`, High: Cam `#EA580C`, Medium: Vàng `#D97706`, Low: Xám đá `#78716C`).
   - **Blocked:** Badge đỏ + viền đứt nét hoặc nền `#FEF2F2` + tooltip lý do tắc nghẽn.
   - **Card Aging:** Badge nhỏ góc dưới (`3d in column`) chuyển vàng khi > 3 ngày, đỏ khi > 7 ngày.
   - **AI Generated:** Badge nhỏ lấp lánh (`Sparkles`) màu vàng hổ phách nhạt `#FEF3C7` để nhận biết task sinh từ AI.
3. **Kéo thả (Drag & Drop):**
   - Card đang kéo: xoay nhẹ `rotate-1`, bóng đổ sâu hơn (`shadow-xl`), opacity `0.95` để có cảm giác nhấc thẻ giấy khỏi bảng gỗ.
