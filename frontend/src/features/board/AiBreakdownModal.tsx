import { useState } from 'react'
import { Check, Loader2, Sparkles } from 'lucide-react'
import { useDispatch, useSelector } from 'react-redux'
import type { RootState } from '../../store'
import { addTask } from '../../store/kancrewSlice'
import type { AiBreakdownDraftTask, Priority } from '../../types/kancrew'
import { WoodyButton, WoodyModal } from '../../components/ui/WoodyPrimitives'

export function AiBreakdownModal({
  open,
  projectId,
  onClose,
}: {
  open: boolean
  projectId: string
  onClose: () => void
}) {
  const dispatch = useDispatch()
  const stories = useSelector((s: RootState) =>
    s.kancrew.stories.filter((st) => st.projectId === projectId),
  )
  const columns = useSelector((s: RootState) =>
    s.kancrew.columns.filter((c) => c.projectId === projectId),
  )
  const users = useSelector((s: RootState) => s.kancrew.users)
  const globalKillSwitch = useSelector((s: RootState) => s.kancrew.globalAiKillSwitch)

  const [selectedStoryId, setSelectedStoryId] = useState<string>(stories[0]?.id ?? '')
  const [customPrompt, setCustomPrompt] = useState('')
  const [loading, setLoading] = useState(false)
  const [drafts, setDrafts] = useState<AiBreakdownDraftTask[]>([])

  const firstColumnId = columns[0]?.id ?? ''

  const handleGenerate = () => {
    setLoading(true)
    setTimeout(() => {
      const story = stories.find((s) => s.id === selectedStoryId)
      const baseTitle = story?.title || customPrompt || 'Tính năng mới'
      setDrafts([
        {
          tempId: 'ai-1',
          selected: true,
          title: `[Backend] Thiết kế DTO & Validation cho ${baseTitle}`,
          description: 'Định nghĩa request/response schema và ràng buộc dữ liệu.',
          priority: 'HIGH',
          estimateHours: 3,
          assigneeId: users[2]?.id ?? null,
          columnId: firstColumnId,
        },
        {
          tempId: 'ai-2',
          selected: true,
          title: `[Frontend] Xây dựng giao diện Preview & Mapping`,
          description: 'Hiển thị bảng xem trước cho phép chỉnh sửa inline trước khi lưu.',
          priority: 'MEDIUM',
          estimateHours: 4,
          assigneeId: users[1]?.id ?? null,
          columnId: firstColumnId,
        },
        {
          tempId: 'ai-3',
          selected: true,
          title: `[QA] Viết Integration Test & Edge-case RBAC`,
          description: 'Kiểm tra phân quyền OWNER/MEMBER/VIEWER và lỗi JSON fallback.',
          priority: 'MEDIUM',
          estimateHours: 2.5,
          assigneeId: users[3]?.id ?? null,
          columnId: firstColumnId,
        },
      ])
      setLoading(false)
    }, 500)
  }

  const handleConfirmInsert = () => {
    drafts
      .filter((d) => d.selected && d.title.trim())
      .forEach((d) => {
        dispatch(
          addTask({
            projectId,
            columnId: d.columnId || firstColumnId,
            title: d.title,
            description: d.description,
            priority: d.priority,
            estimateHours: d.estimateHours,
            assigneeId: d.assigneeId ?? null,
            createdByAi: true,
          }),
        )
      })
    setDrafts([])
    onClose()
  }

  return (
    <WoodyModal
      open={open}
      onClose={onClose}
      title="AI 1 — Chia User Story thành Task (HITL)"
      subtitle="AI đề xuất cấu trúc JSON → Bạn duyệt, chỉnh sửa inline & gán @username trước khi lưu vào Board"
      maxWidth="max-w-4xl"
    >
      <div className="space-y-5">
        {globalKillSwitch ? (
          <div className="p-4 rounded-xl bg-[#FEF2F2] border border-[#FCA5A5] text-sm text-[#B91C1C]">
            Hệ thống AI đang tạm khóa bởi System Admin (AI Kill-Switch). Vui lòng tạo task thủ công.
          </div>
        ) : (
          <>
            <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
              <div>
                <label htmlFor="ai-story-select" className="block text-xs font-semibold text-[#2C1E16] mb-1">
                  Chọn User Story có sẵn
                </label>
                <select
                  id="ai-story-select"
                  value={selectedStoryId}
                  onChange={(e) => setSelectedStoryId(e.target.value)}
                  className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm"
                >
                  {stories.map((s) => (
                    <option key={s.id} value={s.id}>
                      {s.title}
                    </option>
                  ))}
                  <option value="">-- Nhập mô tả tùy chỉnh --</option>
                </select>
              </div>
              <div>
                <label htmlFor="ai-story-custom" className="block text-xs font-semibold text-[#2C1E16] mb-1">
                  Ngữ cảnh bổ sung (tùy chọn)
                </label>
                <input
                  id="ai-story-custom"
                  type="text"
                  value={customPrompt}
                  onChange={(e) => setCustomPrompt(e.target.value)}
                  placeholder="VD: Tách rõ FE, BE và Test..."
                  className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm"
                />
              </div>
            </div>

            <div className="flex items-center justify-between">
              <span className="text-xs text-[#6B5848]">
                Model: <span className="font-mono-code font-semibold">gemini-2.5-flash</span> (Strict JSON Schema)
              </span>
              <WoodyButton variant="primary" onClick={handleGenerate} disabled={loading}>
                {loading ? (
                  <Loader2 className="w-4 h-4 animate-spin" aria-hidden="true" />
                ) : (
                  <Sparkles className="w-4 h-4" aria-hidden="true" />
                )}
                {loading ? 'Đang phân tích...' : 'AI Đề xuất Tasks'}
              </WoodyButton>
            </div>

            {drafts.length > 0 && (
              <div className="space-y-3 pt-3 border-t border-[#E6DAC6]">
                <div className="flex items-center justify-between">
                  <h3 className="text-sm font-bold text-[#2C1E16]">
                    Bảng duyệt HITL Preview ({drafts.filter((d) => d.selected).length}/{drafts.length} được chọn)
                  </h3>
                  <span className="text-xs text-[#6B5848]">Chỉnh sửa trực tiếp trước khi lưu</span>
                </div>

                <div className="overflow-x-auto border border-[#CBB697] rounded-xl">
                  <table className="w-full text-left text-xs">
                    <thead className="bg-[#EFE6D5] text-[#2C1E16] border-b border-[#CBB697]">
                      <tr>
                        <th className="p-2.5 w-8">Chọn</th>
                        <th className="p-2.5">Tiêu đề Task</th>
                        <th className="p-2.5 w-28">Ưu tiên</th>
                        <th className="p-2.5 w-20">Giờ</th>
                        <th className="p-2.5 w-40">Giao cho</th>
                        <th className="p-2.5 w-32">Cột đích</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-[#E6DAC6] bg-[#FFFDF8]">
                      {drafts.map((d, idx) => (
                        <tr key={d.tempId}>
                          <td className="p-2.5 text-center">
                            <input
                              type="checkbox"
                              checked={d.selected}
                              onChange={(e) => {
                                const next = [...drafts]
                                next[idx] = { ...d, selected: e.target.checked }
                                setDrafts(next)
                              }}
                              className="accent-[#D97706]"
                            />
                          </td>
                          <td className="p-2.5">
                            <input
                              type="text"
                              value={d.title}
                              onChange={(e) => {
                                const next = [...drafts]
                                next[idx] = { ...d, title: e.target.value }
                                setDrafts(next)
                              }}
                              className="w-full px-2 py-1 rounded border border-[#E6DAC6] bg-white text-xs font-medium"
                            />
                          </td>
                          <td className="p-2.5">
                            <select
                              value={d.priority}
                              onChange={(e) => {
                                const next = [...drafts]
                                next[idx] = { ...d, priority: e.target.value as Priority }
                                setDrafts(next)
                              }}
                              className="w-full px-2 py-1 rounded border border-[#E6DAC6] bg-white text-xs"
                            >
                              <option value="LOW">LOW</option>
                              <option value="MEDIUM">MEDIUM</option>
                              <option value="HIGH">HIGH</option>
                              <option value="URGENT">URGENT</option>
                            </select>
                          </td>
                          <td className="p-2.5">
                            <input
                              type="number"
                              step="0.5"
                              value={d.estimateHours}
                              onChange={(e) => {
                                const next = [...drafts]
                                next[idx] = { ...d, estimateHours: Number(e.target.value) }
                                setDrafts(next)
                              }}
                              className="w-full px-2 py-1 rounded border border-[#E6DAC6] bg-white text-xs font-mono-code"
                            />
                          </td>
                          <td className="p-2.5">
                            <select
                              value={d.assigneeId ?? ''}
                              onChange={(e) => {
                                const next = [...drafts]
                                next[idx] = { ...d, assigneeId: e.target.value || null }
                                setDrafts(next)
                              }}
                              className="w-full px-2 py-1 rounded border border-[#E6DAC6] bg-white text-xs"
                            >
                              <option value="">Chưa gán</option>
                              {users.map((u) => (
                                <option key={u.id} value={u.id}>
                                  @{u.username}
                                </option>
                              ))}
                            </select>
                          </td>
                          <td className="p-2.5">
                            <select
                              value={d.columnId}
                              onChange={(e) => {
                                const next = [...drafts]
                                next[idx] = { ...d, columnId: e.target.value }
                                setDrafts(next)
                              }}
                              className="w-full px-2 py-1 rounded border border-[#E6DAC6] bg-white text-xs"
                            >
                              {columns.map((c) => (
                                <option key={c.id} value={c.id}>
                                  {c.name}
                                </option>
                              ))}
                            </select>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>

                <div className="flex justify-end gap-2">
                  <WoodyButton variant="secondary" onClick={onClose}>
                    Hủy
                  </WoodyButton>
                  <WoodyButton variant="primary" onClick={handleConfirmInsert}>
                    <Check className="w-4 h-4" aria-hidden="true" />
                    Xác nhận thêm {drafts.filter((d) => d.selected).length} Tasks vào Board
                  </WoodyButton>
                </div>
              </div>
            )}
          </>
        )}
      </div>
    </WoodyModal>
  )
}
