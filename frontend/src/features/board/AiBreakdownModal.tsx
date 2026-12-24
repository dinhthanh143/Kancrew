import { useEffect, useState } from 'react'
import { AlertCircle, Check, Loader2, Plus, Sparkles } from 'lucide-react'
import { useDispatch, useSelector } from 'react-redux'
import type { RootState } from '../../store'
import { addTask } from '../../store/kancrewSlice'
import type { AiBreakdownDraftTask, KanbanColumn, Priority, TaskCard } from '../../types/kancrew'
import { WoodyButton, WoodyModal } from '../../components/ui/WoodyPrimitives'
import { useToast } from '../../components/ui/toastContext'
import { extractApiError } from '../../lib/apiError'
import {
  confirmStoryBreakdownApi,
  createProjectStoryApi,
  fetchProjectStoriesApi,
  previewStoryBreakdownApi,
  type UserStoryDto,
} from './boardApi'
import {
  buildBreakdownConfirmPayload,
  createManualBreakdownDraft,
  validateBreakdownDraft,
  validateBreakdownGenerateInput,
  validateStoryCreationInput,
} from './storyBreakdownHelpers'

interface AiBreakdownModalProps {
  open: boolean
  projectId: string
  useLiveApi?: boolean
  columns?: KanbanColumn[]
  assigneeOptions?: Array<{ userId: string; username: string; fullName?: string }>
  onTasksCreated?: (createdTasks: TaskCard[]) => void
  onClose: () => void
}

export function AiBreakdownModal({
  open,
  projectId,
  useLiveApi = false,
  columns: propColumns,
  assigneeOptions: propAssignees,
  onTasksCreated,
  onClose,
}: AiBreakdownModalProps) {
  const dispatch = useDispatch()
  const toast = useToast()

  const mockStories = useSelector((s: RootState) =>
    s.kancrew.stories.filter((st) => st.projectId === projectId),
  )
  const mockColumns = useSelector((s: RootState) =>
    s.kancrew.columns.filter((c) => c.projectId === projectId),
  )
  const mockUsers = useSelector((s: RootState) => s.kancrew.users)
  const globalKillSwitch = useSelector((s: RootState) => s.kancrew.globalAiKillSwitch)

  const columns = propColumns ?? mockColumns
  const assignees = propAssignees ?? mockUsers.map((u) => ({ userId: u.id, username: u.username, fullName: u.fullName }))
  const firstColumnId = (columns.find((c) => !c.isDoneColumn) ?? columns[0])?.id ?? ''

  const [liveStories, setLiveStories] = useState<UserStoryDto[] | null>(null)
  const [loadedProjectId, setLoadedProjectId] = useState<string | null>(null)

  const [selectedStoryId, setSelectedStoryId] = useState<string>('')
  const [customTitle, setCustomTitle] = useState('')
  const [customContext, setCustomContext] = useState('')

  const [newStoryOpen, setNewStoryOpen] = useState(false)
  const [newStoryTitle, setNewStoryTitle] = useState('')
  const [newStoryDesc, setNewStoryDesc] = useState('')
  const [creatingStory, setCreatingStory] = useState(false)

  const [generating, setGenerating] = useState(false)
  const [confirming, setConfirming] = useState(false)
  const [errorMessage, setErrorMessage] = useState<string | null>(null)
  const [fallbackBanner, setFallbackBanner] = useState<string | null>(null)
  const [drafts, setDrafts] = useState<AiBreakdownDraftTask[]>([])

  useEffect(() => {
    if (!open || !useLiveApi || !projectId || loadedProjectId === projectId) {
      return
    }
    let active = true
    fetchProjectStoriesApi(projectId)
      .then((stories) => {
        if (!active) return
        setLiveStories(stories)
        setLoadedProjectId(projectId)
        if (stories.length > 0) {
          setSelectedStoryId((prev) => prev || stories[0].id)
        }
      })
      .catch(() => {
        if (!active) return
        setLiveStories([])
        setLoadedProjectId(projectId)
      })
    return () => {
      active = false
    }
  }, [open, useLiveApi, projectId, loadedProjectId])

  const stories = useLiveApi
    ? (liveStories ?? [])
    : mockStories.map((s) => ({
        id: s.id,
        projectId: s.projectId,
        title: s.title,
        description: s.description,
        acceptanceCriteria: s.acceptanceCriteria,
        priority: s.priority,
        createdBy: '',
        createdAt: '',
      }))

  const activeStoryId = selectedStoryId || (!useLiveApi ? (stories[0]?.id ?? '') : '')
  const validColumnIds = new Set(columns.map((c) => c.id))

  const handleCreateStory = async (e: React.FormEvent) => {
    e.preventDefault()
    const err = validateStoryCreationInput(newStoryTitle)
    if (err) {
      setErrorMessage(err)
      return
    }
    setCreatingStory(true)
    setErrorMessage(null)
    try {
      const created = await createProjectStoryApi(projectId, {
        title: newStoryTitle.trim(),
        description: newStoryDesc.trim() || null,
        priority: 'MEDIUM',
      })
      setLiveStories((prev) => [created, ...(prev ?? [])])
      setSelectedStoryId(created.id)
      setNewStoryTitle('')
      setNewStoryDesc('')
      setNewStoryOpen(false)
      toast.success('Đã lưu User Story mới.')
    } catch (errObj) {
      const apiErr = extractApiError(errObj)
      setErrorMessage(apiErr.message || 'Không thể tạo User Story.')
    } finally {
      setCreatingStory(false)
    }
  }

  const handleGenerate = async () => {
    const validationErr = validateBreakdownGenerateInput(activeStoryId, customTitle, customContext)
    if (validationErr) {
      setErrorMessage(validationErr)
      return
    }

    setErrorMessage(null)
    setFallbackBanner(null)
    setGenerating(true)

    if (!useLiveApi) {
      const story = stories.find((s) => s.id === activeStoryId)
      const baseTitle = story?.title || customTitle || customContext || 'Tính năng mới'
      setDrafts([
        {
          tempId: 'ai-1',
          selected: true,
          title: `[Backend] Thiết kế DTO & Validation cho ${baseTitle}`,
          description: 'Định nghĩa request/response schema và ràng buộc dữ liệu.',
          priority: 'HIGH',
          estimateHours: 3,
          assigneeId: assignees[1]?.userId ?? null,
          columnId: firstColumnId,
        },
        {
          tempId: 'ai-2',
          selected: true,
          title: `[Frontend] Xây dựng giao diện Preview & Mapping`,
          description: 'Hiển thị bảng xem trước cho phép chỉnh sửa inline trước khi lưu.',
          priority: 'MEDIUM',
          estimateHours: 4,
          assigneeId: assignees[0]?.userId ?? null,
          columnId: firstColumnId,
        },
      ])
      setGenerating(false)
      return
    }

    try {
      const res = await previewStoryBreakdownApi(projectId, {
        storyId: activeStoryId || null,
        customTitle: !activeStoryId && customTitle.trim() ? customTitle.trim() : null,
        customContext: customContext.trim() || null,
      })

      if (res.usedFallback) {
        setFallbackBanner(
          res.fallbackReason ||
            'AI tạm thời không phản hồi hợp lệ. Bạn có thể tự thêm các task thủ công bên dưới.',
        )
        setDrafts([createManualBreakdownDraft(firstColumnId, 1)])
      } else {
        setDrafts(
          res.drafts.map((d) => ({
            tempId: d.tempId,
            selected: true,
            title: d.title,
            description: d.description ?? '',
            priority: d.priority,
            estimateHours: Number(d.estimateHours ?? 2),
            assigneeId: d.assigneeId ?? null,
            columnId: d.columnId || firstColumnId,
          })),
        )
      }
    } catch (errObj) {
      const apiErr = extractApiError(errObj)
      setErrorMessage(apiErr.message || 'Không thể gọi AI Breakdown.')
    } finally {
      setGenerating(false)
    }
  }

  const draftErrors = drafts.map((d) =>
    d.selected ? validateBreakdownDraft(d, validColumnIds) : null,
  )
  const selectedDraftsCount = drafts.filter((d) => d.selected).length
  const hasSelectedErrors = draftErrors.some((e) => e !== null)

  const handleConfirmInsert = async () => {
    if (selectedDraftsCount === 0 || hasSelectedErrors) return

    if (!useLiveApi) {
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
      return
    }

    setConfirming(true)
    setErrorMessage(null)
    try {
      const payload = buildBreakdownConfirmPayload(activeStoryId, drafts)
      const created = await confirmStoryBreakdownApi(projectId, payload)
      toast.success(`Đã thêm ${created.length} task từ AI Story Breakdown vào Board!`)
      onTasksCreated?.(created)
      setDrafts([])
      setFallbackBanner(null)
      onClose()
    } catch (errObj) {
      const apiErr = extractApiError(errObj)
      setErrorMessage(apiErr.message || 'Không thể lưu danh sách task vào bảng.')
      toast.error(apiErr.message || 'Lỗi khi lưu tasks.')
    } finally {
      setConfirming(false)
    }
  }

  return (
    <WoodyModal
      open={open}
      onClose={onClose}
      title="AI 1 — Chia User Story thành Task (HITL)"
      subtitle="AI đề xuất cấu trúc JSON → Bạn duyệt, chỉnh sửa inline & gán @username trước khi lưu vào Board"
      maxWidth="max-w-5xl"
    >
      <div className="space-y-5">
        {!useLiveApi && globalKillSwitch ? (
          <div className="p-4 rounded-xl bg-[#FEF2F2] border border-[#FCA5A5] text-sm text-[#B91C1C]">
            Hệ thống AI đang tạm khóa bởi System Admin (AI Kill-Switch). Vui lòng tạo task thủ công.
          </div>
        ) : (
          <>
            <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
              <div>
                <div className="flex items-center justify-between mb-1">
                  <label htmlFor="ai-story-select" className="block text-xs font-semibold text-[#2C1E16]">
                    Chọn User Story có sẵn
                  </label>
                  {useLiveApi && (
                    <button
                      type="button"
                      onClick={() => setNewStoryOpen((v) => !v)}
                      className="text-[11px] font-semibold text-[#D97706] hover:underline cursor-pointer"
                    >
                      {newStoryOpen ? 'Đóng form Story' : '+ Tạo User Story mới'}
                    </button>
                  )}
                </div>
                <select
                  id="ai-story-select"
                  value={activeStoryId}
                  onChange={(e) => setSelectedStoryId(e.target.value)}
                  className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm"
                >
                  {stories.map((s) => (
                    <option key={s.id} value={s.id}>
                      {s.title}
                    </option>
                  ))}
                  <option value="">-- Nhập tiêu đề tùy chỉnh --</option>
                </select>
              </div>
              <div>
                <label htmlFor="ai-story-custom" className="block text-xs font-semibold text-[#2C1E16] mb-1">
                  {activeStoryId ? 'Ngữ cảnh bổ sung (tùy chọn)' : 'Tiêu đề tính năng tùy chỉnh *'}
                </label>
                {!activeStoryId ? (
                  <input
                    id="ai-story-custom"
                    type="text"
                    maxLength={200}
                    value={customTitle}
                    onChange={(e) => setCustomTitle(e.target.value)}
                    placeholder="VD: Xây dựng Audit Log & Rate Limiter..."
                    className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm"
                  />
                ) : (
                  <input
                    id="ai-story-custom"
                    type="text"
                    maxLength={2000}
                    value={customContext}
                    onChange={(e) => setCustomContext(e.target.value)}
                    placeholder="VD: Tách rõ FE, BE và Integration Test..."
                    className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm"
                  />
                )}
              </div>
            </div>

            {!activeStoryId && (
              <div>
                <label htmlFor="ai-story-extra-ctx" className="block text-xs font-semibold text-[#2C1E16] mb-1">
                  Ngữ cảnh / Acceptance Criteria bổ sung (tùy chọn)
                </label>
                <input
                  id="ai-story-extra-ctx"
                  type="text"
                  maxLength={2000}
                  value={customContext}
                  onChange={(e) => setCustomContext(e.target.value)}
                  placeholder="VD: Áp dụng Dual-Scope RBAC và Flyway migration..."
                  className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm"
                />
              </div>
            )}

            {newStoryOpen && useLiveApi && (
              <form
                onSubmit={(e) => void handleCreateStory(e)}
                className="p-3.5 rounded-xl bg-[#EFE6D5]/80 border border-[#CBB697] space-y-3"
              >
                <p className="text-xs font-bold text-[#2C1E16]">Lưu User Story mới vào dự án</p>
                <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
                  <input
                    type="text"
                    maxLength={200}
                    aria-label="Tiêu đề User Story mới"
                    value={newStoryTitle}
                    onChange={(e) => setNewStoryTitle(e.target.value)}
                    placeholder="Tiêu đề User Story (tối đa 200 ký tự)..."
                    className="px-3 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs"
                  />
                  <input
                    type="text"
                    aria-label="Mô tả ngắn User Story"
                    value={newStoryDesc}
                    onChange={(e) => setNewStoryDesc(e.target.value)}
                    placeholder="Mô tả ngắn & tiêu chí nghiệm thu..."
                    className="px-3 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs"
                  />
                </div>
                <div className="flex justify-end gap-2">
                  <WoodyButton type="button" size="sm" variant="secondary" onClick={() => setNewStoryOpen(false)}>
                    Hủy
                  </WoodyButton>
                  <WoodyButton type="submit" size="sm" variant="primary" disabled={creatingStory}>
                    {creatingStory ? 'Đang lưu...' : 'Lưu User Story'}
                  </WoodyButton>
                </div>
              </form>
            )}

            <div className="flex flex-wrap items-center justify-between gap-2">
              <span className="text-xs text-[#6B5848]">
                Model: <span className="font-mono-code font-semibold">gemini-2.5-flash</span> (Strict JSON Schema · Timeout 25s · Retry 2x)
              </span>
              <div className="flex items-center gap-2">
                <WoodyButton
                  type="button"
                  size="sm"
                  variant="secondary"
                  onClick={() => setDrafts((prev) => [...prev, createManualBreakdownDraft(firstColumnId, prev.length + 1)])}
                >
                  <Plus className="w-3.5 h-3.5" aria-hidden="true" />
                  Thêm dòng thủ công
                </WoodyButton>
                <WoodyButton type="button" variant="primary" onClick={() => void handleGenerate()} disabled={generating}>
                  {generating ? (
                    <Loader2 className="w-4 h-4 animate-spin" aria-hidden="true" />
                  ) : (
                    <Sparkles className="w-4 h-4" aria-hidden="true" />
                  )}
                  {generating ? 'Đang phân tích...' : 'AI Đề xuất Tasks'}
                </WoodyButton>
              </div>
            </div>

            {errorMessage && (
              <div className="p-3 rounded-lg bg-[#FEF2F2] border border-[#FCA5A5] text-xs text-[#B91C1C] flex items-center gap-2" role="alert">
                <AlertCircle className="w-4 h-4 shrink-0" aria-hidden="true" />
                <span>{errorMessage}</span>
              </div>
            )}

            {fallbackBanner && (
              <div className="p-3 rounded-lg bg-[#FEF3C7] border border-[#F59E0B]/50 text-xs text-[#92400E] flex items-center gap-2" role="status">
                <AlertCircle className="w-4 h-4 shrink-0 text-[#D97706]" aria-hidden="true" />
                <span>{fallbackBanner}</span>
              </div>
            )}

            {drafts.length > 0 && (
              <div className="space-y-3 pt-3 border-t border-[#E6DAC6]">
                <div className="flex items-center justify-between">
                  <h3 className="text-sm font-bold text-[#2C1E16]">
                    Bảng duyệt HITL Preview ({selectedDraftsCount}/{drafts.length} được chọn)
                  </h3>
                  <span className="text-xs text-[#6B5848]">Chỉnh sửa trực tiếp trước khi lưu (@Transactional)</span>
                </div>

                <div className="overflow-x-auto max-h-80 border border-[#CBB697] rounded-xl wood-scroll">
                  <table className="w-full text-left text-xs">
                    <thead className="bg-[#EFE6D5] text-[#2C1E16] border-b border-[#CBB697] sticky top-0 z-10">
                      <tr>
                        <th className="p-2.5 w-8">Chọn</th>
                        <th className="p-2.5 min-w-[220px]">Tiêu đề & Mô tả Task *</th>
                        <th className="p-2.5 w-28">Ưu tiên</th>
                        <th className="p-2.5 w-20">Giờ</th>
                        <th className="p-2.5 w-40">Giao cho</th>
                        <th className="p-2.5 w-36">Cột đích *</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-[#E6DAC6] bg-[#FFFDF8]">
                      {drafts.map((d, idx) => {
                        const rowErr = draftErrors[idx]
                        return (
                          <tr key={d.tempId} className={!d.selected ? 'opacity-50' : rowErr ? 'bg-[#FEF2F2]/60' : undefined}>
                            <td className="p-2.5 text-center align-top">
                              <input
                                type="checkbox"
                                aria-label={`Chọn task đề xuất ${idx + 1}`}
                                checked={d.selected}
                                onChange={(e) => {
                                  const next = [...drafts]
                                  next[idx] = { ...d, selected: e.target.checked }
                                  setDrafts(next)
                                }}
                                className="accent-[#D97706] mt-1.5"
                              />
                            </td>
                            <td className="p-2.5 align-top space-y-1">
                              <input
                                type="text"
                                maxLength={255}
                                aria-label={`Tiêu đề task ${idx + 1}`}
                                value={d.title}
                                placeholder="Nhập tiêu đề task..."
                                onChange={(e) => {
                                  const next = [...drafts]
                                  next[idx] = { ...d, title: e.target.value }
                                  setDrafts(next)
                                }}
                                className={`w-full px-2 py-1 rounded border bg-white text-xs font-medium ${
                                  rowErr ? 'border-[#B91C1C]' : 'border-[#E6DAC6]'
                                }`}
                              />
                              <input
                                type="text"
                                aria-label={`Mô tả task ${idx + 1}`}
                                value={d.description}
                                placeholder="Mô tả ngắn (tùy chọn)..."
                                onChange={(e) => {
                                  const next = [...drafts]
                                  next[idx] = { ...d, description: e.target.value }
                                  setDrafts(next)
                                }}
                                className="w-full px-2 py-1 rounded border border-[#E6DAC6] bg-white text-[11px] text-[#6B5848]"
                              />
                              {rowErr && <p className="text-[11px] text-[#B91C1C] font-medium">{rowErr}</p>}
                            </td>
                            <td className="p-2.5 align-top">
                              <select
                                aria-label={`Độ ưu tiên task ${idx + 1}`}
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
                            <td className="p-2.5 align-top">
                              <input
                                type="number"
                                step="0.5"
                                min={0}
                                max={999.99}
                                aria-label={`Estimate giờ task ${idx + 1}`}
                                value={d.estimateHours}
                                onChange={(e) => {
                                  const next = [...drafts]
                                  next[idx] = { ...d, estimateHours: Number(e.target.value) }
                                  setDrafts(next)
                                }}
                                className="w-full px-2 py-1 rounded border border-[#E6DAC6] bg-white text-xs font-mono-code"
                              />
                            </td>
                            <td className="p-2.5 align-top">
                              <select
                                aria-label={`Giao task ${idx + 1} cho thành viên`}
                                value={d.assigneeId ?? ''}
                                onChange={(e) => {
                                  const next = [...drafts]
                                  next[idx] = { ...d, assigneeId: e.target.value || null }
                                  setDrafts(next)
                                }}
                                className="w-full px-2 py-1 rounded border border-[#E6DAC6] bg-white text-xs"
                              >
                                <option value="">Chưa gán</option>
                                {assignees.map((u) => (
                                  <option key={u.userId} value={u.userId}>
                                    @{u.username}
                                  </option>
                                ))}
                              </select>
                            </td>
                            <td className="p-2.5 align-top">
                              <select
                                aria-label={`Cột đích task ${idx + 1}`}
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
                        )
                      })}
                    </tbody>
                  </table>
                </div>

                <div className="flex flex-wrap items-center justify-end gap-2">
                  <WoodyButton type="button" variant="secondary" onClick={onClose} disabled={confirming}>
                    Hủy
                  </WoodyButton>
                  <WoodyButton
                    type="button"
                    variant="primary"
                    onClick={() => void handleConfirmInsert()}
                    disabled={confirming || selectedDraftsCount === 0 || hasSelectedErrors}
                  >
                    <Check className="w-4 h-4" aria-hidden="true" />
                    {confirming
                      ? 'Đang lưu...'
                      : `Xác nhận thêm ${selectedDraftsCount} Tasks vào Board`}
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
