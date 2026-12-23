import React, { useEffect, useState } from 'react'
import {
  AlertOctagon,
  Check,
  CheckSquare,
  Clock,
  Eye,
  MessageSquare,
  Pencil,
  Plus,
  Send,
  Sparkles,
} from 'lucide-react'
import { useDispatch, useSelector } from 'react-redux'
import type { RootState } from '../../store'
import { addComment, addSubtask, toggleSubtask, updateTask } from '../../store/kancrewSlice'
import type { KanbanColumn, Priority, Subtask, TaskCard, TaskComment } from '../../types/kancrew'
import { Avatar, PriorityBadge, WoodyButton, WoodyModal } from '../../components/ui/WoodyPrimitives'
import { useToast } from '../../components/ui/toastContext'
import { extractApiError } from '../../lib/apiError'
import { validateBlockedReason } from './boardOptimistic'
import { SafeMarkdown } from './SafeMarkdownView'
import {
  addCommentApi,
  createSubtaskApi,
  fetchCommentsApi,
  fetchSubtasksApi,
  fetchTaskActivitiesApi,
  updateSubtaskApi,
  updateTaskApi,
  type ActivityLogDto,
} from './boardApi'

export interface ModalAssigneeOption {
  userId: string
  username: string
  fullName: string
}

export function CardDetailModal({
  task,
  projectColumns,
  assigneeOptions,
  canEdit,
  useLiveApi,
  onTaskUpdated,
  onMoveColumn,
  onClose,
}: {
  task: TaskCard | null
  projectColumns: KanbanColumn[]
  assigneeOptions: ModalAssigneeOption[]
  canEdit: boolean
  useLiveApi: boolean
  onTaskUpdated?: (updated: TaskCard) => void
  onMoveColumn?: (taskId: string, targetColumnId: string) => void
  onClose: () => void
}) {
  const dispatch = useDispatch()
  const toast = useToast()
  const user = useSelector((s: RootState) => s.auth.user)
  const mockLogs = useSelector((s: RootState) => s.kancrew.activityLogs)

  const [editingTitle, setEditingTitle] = useState(false)
  const [titleDraft, setTitleDraft] = useState('')
  const [descMode, setDescMode] = useState<'PREVIEW' | 'EDIT'>('PREVIEW')
  const [descDraft, setDescDraft] = useState('')

  const [newSubtask, setNewSubtask] = useState('')
  const [newComment, setNewComment] = useState('')
  const [blockedReasonDraft, setBlockedReasonDraft] = useState('')
  const [blockedError, setBlockedError] = useState<string | null>(null)

  const [liveSubtasks, setLiveSubtasks] = useState<Subtask[] | null>(null)
  const [liveComments, setLiveComments] = useState<TaskComment[] | null>(null)
  const [liveActivities, setLiveActivities] = useState<ActivityLogDto[] | null>(null)

  useEffect(() => {
    if (!task || !useLiveApi) return
    let active = true
    Promise.all([
      fetchSubtasksApi(task.projectId, task.id),
      fetchCommentsApi(task.projectId, task.id),
      fetchTaskActivitiesApi(task.projectId, task.id),
    ])
      .then(([subs, cmts, acts]) => {
        if (!active) return
        setLiveSubtasks(subs)
        setLiveComments(
          cmts.map((c) => ({
            id: c.id,
            taskId: c.taskId,
            userId: c.authorId,
            username: c.authorUsername,
            fullName: c.authorFullName,
            content: c.content,
            createdAt: c.createdAt,
          })),
        )
        setLiveActivities(acts)
      })
      .catch(() => {
        // Keep existing card data visible if secondary collaboration fetch fails
      })
    return () => {
      active = false
    }
  }, [task, useLiveApi])

  if (!task) return null

  const subtasks = useLiveApi ? (liveSubtasks ?? task.subtasks) : task.subtasks
  const comments = useLiveApi ? (liveComments ?? task.comments) : task.comments
  const taskLogs = useLiveApi
    ? (liveActivities ?? [])
    : mockLogs
        .filter((l) => l.taskId === task.id)
        .map((l) => ({
          id: l.id,
          actorUsername: l.actorUsername,
          detail: l.detail,
        }))

  const handleSaveTitle = async () => {
    const trimmed = titleDraft.trim()
    setEditingTitle(false)
    if (!trimmed || trimmed === task.title || !canEdit) return

    if (!useLiveApi) {
      dispatch(updateTask({ id: task.id, title: trimmed }))
      return
    }
    try {
      const updated = await updateTaskApi(task.projectId, task.id, { title: trimmed })
      onTaskUpdated?.({ ...updated, subtasks, comments })
      toast.success('Đã cập nhật tiêu đề')
    } catch (err) {
      toast.error('Cập nhật tiêu đề thất bại', extractApiError(err).message)
    }
  }

  const handleSaveDescription = async () => {
    if (!canEdit) return
    if (!useLiveApi) {
      dispatch(updateTask({ id: task.id, description: descDraft }))
      setDescMode('PREVIEW')
      return
    }
    try {
      const updated = await updateTaskApi(task.projectId, task.id, { description: descDraft })
      onTaskUpdated?.({ ...updated, subtasks, comments })
      setDescMode('PREVIEW')
      toast.success('Đã lưu mô tả Markdown')
    } catch (err) {
      toast.error('Lưu mô tả thất bại', extractApiError(err).message)
    }
  }

  const handleToggleBlocked = async () => {
    if (!canEdit) return
    const nextBlocked = !task.isBlocked
    if (nextBlocked) {
      const err = validateBlockedReason(true, blockedReasonDraft)
      if (err) {
        setBlockedError(err)
        return
      }
      setBlockedError(null)
    }

    if (!useLiveApi) {
      if (nextBlocked) {
        dispatch(updateTask({ id: task.id, isBlocked: true, blockedReason: blockedReasonDraft.trim() }))
        setBlockedReasonDraft('')
      } else {
        dispatch(updateTask({ id: task.id, isBlocked: false, blockedReason: null }))
      }
      return
    }

    try {
      const updated = await updateTaskApi(
        task.projectId,
        task.id,
        nextBlocked
          ? { isBlocked: true, blockedReason: blockedReasonDraft.trim() }
          : { isBlocked: false, clearBlockedReason: true },
      )
      onTaskUpdated?.({ ...updated, subtasks, comments })
      setBlockedReasonDraft('')
      toast.info(nextBlocked ? 'Đã gắn cờ Blocked' : 'Đã gỡ cờ Blocked')
    } catch (err) {
      const parsed = extractApiError(err)
      setBlockedError(parsed.message)
      toast.error('Cập nhật trạng thái Blocked thất bại', parsed.message)
    }
  }

  const handleAddSubtask = async (e: React.FormEvent) => {
    e.preventDefault()
    const title = newSubtask.trim()
    if (!title || !canEdit) return

    if (!useLiveApi) {
      dispatch(addSubtask({ taskId: task.id, title }))
      setNewSubtask('')
      return
    }
    try {
      const created = await createSubtaskApi(task.projectId, task.id, title)
      setLiveSubtasks((prev) => [...(prev ?? []), created])
      setNewSubtask('')
    } catch (err) {
      toast.error('Thêm subtask thất bại', extractApiError(err).message)
    }
  }

  const handleToggleSubtask = async (sub: Subtask) => {
    if (!canEdit) return
    if (!useLiveApi) {
      dispatch(toggleSubtask({ taskId: task.id, subtaskId: sub.id }))
      return
    }
    try {
      const updated = await updateSubtaskApi(task.projectId, task.id, sub.id, {
        isCompleted: !sub.isCompleted,
      })
      setLiveSubtasks((prev) => (prev ?? []).map((s) => (s.id === sub.id ? updated : s)))
    } catch (err) {
      toast.error('Cập nhật subtask thất bại', extractApiError(err).message)
    }
  }

  const handleAddComment = async (e: React.FormEvent) => {
    e.preventDefault()
    const content = newComment.trim()
    if (!content || !canEdit || !user) return

    if (!useLiveApi) {
      dispatch(
        addComment({
          taskId: task.id,
          userId: user.id,
          username: user.username,
          fullName: user.fullName,
          content,
        }),
      )
      setNewComment('')
      return
    }
    try {
      const created = await addCommentApi(task.projectId, task.id, content)
      setLiveComments((prev) => [
        ...(prev ?? []),
        {
          id: created.id,
          taskId: created.taskId,
          userId: created.authorId,
          username: created.authorUsername,
          fullName: created.authorFullName,
          content: created.content,
          createdAt: created.createdAt,
        },
      ])
      setNewComment('')
      if (created.mentionedUsernames.length > 0) {
        toast.info('Đã gửi @mention', `Nhắc tới ${created.mentionedUsernames.map((u) => `@${u}`).join(', ')}`)
      }
    } catch (err) {
      toast.error('Gửi bình luận thất bại', extractApiError(err).message)
    }
  }

  const handleMetadataPatch = async (patch: {
    assigneeId?: string | null
    priority?: Priority
    estimateHours?: number | null
    dueDate?: string | null
  }) => {
    if (!canEdit) return
    if (!useLiveApi) {
      dispatch(updateTask({ id: task.id, ...patch }))
      return
    }
    try {
      const updated = await updateTaskApi(task.projectId, task.id, {
        assigneeId: patch.assigneeId ?? undefined,
        clearAssignee: patch.assigneeId === null ? true : undefined,
        priority: patch.priority,
        estimateHours: patch.estimateHours ?? undefined,
        dueDate: patch.dueDate ?? undefined,
        clearDueDate: patch.dueDate === null ? true : undefined,
      })
      onTaskUpdated?.({ ...updated, subtasks, comments })
    } catch (err) {
      toast.error('Cập nhật thẻ thất bại', extractApiError(err).message)
    }
  }

  return (
    <WoodyModal
      open={Boolean(task)}
      onClose={onClose}
      title={`${task.taskKey} — ${task.title}`}
      subtitle={task.createdByAi ? 'Task được đề xuất bởi AI Story Breakdown' : 'Chi tiết thẻ Kanban'}
      maxWidth="max-w-3xl"
    >
      <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
        {/* Main Column */}
        <div className="md:col-span-2 space-y-5">
          {/* Inline Title Edit */}
          {canEdit && (
            <div className="flex items-center gap-2">
              {editingTitle ? (
                <div className="flex-1 flex items-center gap-2">
                  <input
                    type="text"
                    aria-label="Sửa tiêu đề thẻ"
                    value={titleDraft}
                    onChange={(e) => setTitleDraft(e.target.value)}
                    onKeyDown={(e) => {
                      if (e.key === 'Enter') {
                        e.preventDefault()
                        void handleSaveTitle()
                      } else if (e.key === 'Escape') {
                        setEditingTitle(false)
                      }
                    }}
                    autoFocus
                    className="flex-1 px-3 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#D97706] text-sm font-semibold"
                  />
                  <WoodyButton size="sm" variant="primary" onClick={() => void handleSaveTitle()}>
                    <Check className="w-3.5 h-3.5" aria-hidden="true" />
                    Lưu
                  </WoodyButton>
                </div>
              ) : (
                <button
                  type="button"
                  onClick={() => {
                    setTitleDraft(task.title)
                    setEditingTitle(true)
                  }}
                  className="inline-flex items-center gap-1.5 text-xs font-medium text-[#6B5848] hover:text-[#2C1E16] cursor-pointer"
                >
                  <Pencil className="w-3.5 h-3.5" aria-hidden="true" />
                  Đổi tiêu đề thẻ inline
                </button>
              )}
            </div>
          )}

          {/* Blocked Banner */}
          {task.isBlocked && (
            <div className="p-3 rounded-lg bg-[#FEF2F2] border border-[#FCA5A5] flex items-start gap-2.5">
              <AlertOctagon className="w-5 h-5 text-[#B91C1C] shrink-0 mt-0.5" aria-hidden="true" />
              <div>
                <p className="text-xs font-bold text-[#B91C1C]">Task đang bị Blocked</p>
                <p className="text-xs text-[#2C1E16] mt-0.5">{task.blockedReason}</p>
              </div>
            </div>
          )}

          {/* XSS-safe Markdown Description Preview / Edit */}
          <div className="space-y-2">
            <div className="flex items-center justify-between">
              <span className="text-xs font-bold uppercase tracking-wider text-[#6B5848]">
                Mô tả (Markdown XSS-safe)
              </span>
              {canEdit && (
                <div className="inline-flex rounded-lg border border-[#CBB697] overflow-hidden bg-[#EFE6D5]">
                  <button
                    type="button"
                    onClick={() => setDescMode('PREVIEW')}
                    className={`px-2.5 py-1 text-[11px] font-semibold inline-flex items-center gap-1 cursor-pointer ${
                      descMode === 'PREVIEW' ? 'bg-[#3E2723] text-[#FDF8F0]' : 'text-[#2C1E16]'
                    }`}
                  >
                    <Eye className="w-3 h-3" aria-hidden="true" />
                    Xem
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      setDescDraft(task.description)
                      setDescMode('EDIT')
                    }}
                    className={`px-2.5 py-1 text-[11px] font-semibold inline-flex items-center gap-1 cursor-pointer ${
                      descMode === 'EDIT' ? 'bg-[#3E2723] text-[#FDF8F0]' : 'text-[#2C1E16]'
                    }`}
                  >
                    <Pencil className="w-3 h-3" aria-hidden="true" />
                    Sửa
                  </button>
                </div>
              )}
            </div>

            {descMode === 'EDIT' && canEdit ? (
              <div className="space-y-2">
                <textarea
                  id="card-desc"
                  aria-label="Nội dung mô tả Markdown"
                  rows={4}
                  value={descDraft}
                  onChange={(e) => setDescDraft(e.target.value)}
                  className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs font-mono-code text-[#2C1E16] focus:outline-none focus:border-[#D97706]"
                />
                <div className="flex justify-end gap-2">
                  <WoodyButton size="sm" variant="secondary" onClick={() => setDescMode('PREVIEW')}>
                    Hủy
                  </WoodyButton>
                  <WoodyButton size="sm" variant="primary" onClick={() => void handleSaveDescription()}>
                    Lưu mô tả
                  </WoodyButton>
                </div>
              </div>
            ) : (
              <div className="p-3 rounded-lg bg-[#FAF5EB] border border-[#E6DAC6]">
                <SafeMarkdown content={task.description} />
              </div>
            )}
          </div>

          {/* Subtasks */}
          <div className="space-y-2.5">
            <h3 className="text-xs font-bold uppercase tracking-wider text-[#6B5848] flex items-center gap-1.5">
              <CheckSquare className="w-4 h-4" aria-hidden="true" />
              Subtasks ({subtasks.filter((s) => s.isCompleted).length}/{subtasks.length})
            </h3>
            <div className="space-y-1.5">
              {subtasks.map((sub) => (
                <label
                  key={sub.id}
                  className="flex items-center gap-2.5 p-2 rounded-lg bg-[#FAF5EB] border border-[#E6DAC6] cursor-pointer"
                >
                  <input
                    type="checkbox"
                    disabled={!canEdit}
                    checked={sub.isCompleted}
                    onChange={() => void handleToggleSubtask(sub)}
                    className="rounded accent-[#3F6212]"
                  />
                  <span
                    className={`text-xs ${
                      sub.isCompleted ? 'line-through text-[#9A8674]' : 'text-[#2C1E16]'
                    }`}
                  >
                    {sub.title}
                  </span>
                </label>
              ))}
            </div>
            {canEdit && (
              <form onSubmit={(e) => void handleAddSubtask(e)} className="flex gap-2">
                <input
                  type="text"
                  value={newSubtask}
                  onChange={(e) => setNewSubtask(e.target.value)}
                  placeholder="Thêm việc nhỏ (subtask)..."
                  className="flex-1 px-3 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs focus:outline-none focus:border-[#D97706]"
                />
                <WoodyButton type="submit" size="sm" variant="secondary">
                  <Plus className="w-3.5 h-3.5" aria-hidden="true" />
                  Thêm
                </WoodyButton>
              </form>
            )}
          </div>

          {/* Comments (@mention) */}
          <div className="space-y-3 pt-2 border-t border-[#E6DAC6]">
            <h3 className="text-xs font-bold uppercase tracking-wider text-[#6B5848] flex items-center gap-1.5">
              <MessageSquare className="w-4 h-4" aria-hidden="true" />
              Bình luận (@mention)
            </h3>
            <div className="space-y-2.5">
              {comments.length === 0 ? (
                <p className="text-xs text-[#9A8674]">Chưa có bình luận nào.</p>
              ) : (
                comments.map((c) => (
                  <div key={c.id} className="flex items-start gap-2.5 p-2.5 rounded-lg bg-[#FAF5EB] border border-[#E6DAC6]">
                    <Avatar name={c.fullName} username={c.username} size="sm" />
                    <div className="min-w-0 flex-1">
                      <div className="flex items-center gap-2">
                        <span className="text-xs font-semibold text-[#2C1E16]">{c.fullName}</span>
                        <span className="text-[11px] font-mono-code text-[#6B5848]">@{c.username}</span>
                      </div>
                      <p className="text-xs text-[#2C1E16] mt-1">{c.content}</p>
                    </div>
                  </div>
                ))
              )}
            </div>
            {canEdit && (
              <form onSubmit={(e) => void handleAddComment(e)} className="flex gap-2">
                <input
                  type="text"
                  value={newComment}
                  onChange={(e) => setNewComment(e.target.value)}
                  placeholder="Nhập bình luận, dùng @username để nhắc đồng đội..."
                  className="flex-1 px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs focus:outline-none focus:border-[#D97706]"
                />
                <WoodyButton type="submit" size="sm" variant="primary">
                  <Send className="w-3.5 h-3.5" aria-hidden="true" />
                  Gửi
                </WoodyButton>
              </form>
            )}
          </div>

          {/* Activity Log */}
          {taskLogs.length > 0 && (
            <div className="space-y-2 pt-2 border-t border-[#E6DAC6]">
              <h3 className="text-xs font-bold uppercase tracking-wider text-[#6B5848] flex items-center gap-1.5">
                <Clock className="w-3.5 h-3.5" aria-hidden="true" />
                Nhật ký hoạt động
              </h3>
              {taskLogs.map((log) => (
                <p key={log.id} className="text-[11px] text-[#6B5848]">
                  <span className="font-mono-code font-semibold text-[#2C1E16]">@{log.actorUsername}</span>:{' '}
                  {'detail' in log ? log.detail : log.action}
                </p>
              ))}
            </div>
          )}
        </div>

        {/* Side Metadata */}
        <div className="space-y-4 p-4 rounded-xl bg-[#EFE6D5]/70 border border-[#CBB697] h-fit">
          <div>
            <label htmlFor="card-col" className="block text-[11px] font-bold text-[#6B5848] mb-1">
              Cột hiện tại
            </label>
            <select
              id="card-col"
              disabled={!canEdit}
              value={task.columnId}
              onChange={(e) => onMoveColumn?.(task.id, e.target.value)}
              className="w-full px-2.5 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs font-medium"
            >
              {projectColumns.map((col) => (
                <option key={col.id} value={col.id}>
                  {col.name}
                </option>
              ))}
            </select>
          </div>

          <div>
            <label htmlFor="card-assignee" className="block text-[11px] font-bold text-[#6B5848] mb-1">
              Người thực hiện (@username)
            </label>
            <select
              id="card-assignee"
              disabled={!canEdit}
              value={task.assigneeId ?? ''}
              onChange={(e) => void handleMetadataPatch({ assigneeId: e.target.value || null })}
              className="w-full px-2.5 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs"
            >
              <option value="">Chưa gán</option>
              {assigneeOptions.map((u) => (
                <option key={u.userId} value={u.userId}>
                  @{u.username} — {u.fullName}
                </option>
              ))}
            </select>
          </div>

          <div>
            <label htmlFor="card-prio" className="block text-[11px] font-bold text-[#6B5848] mb-1">
              Độ ưu tiên
            </label>
            <div className="flex items-center gap-2">
              <select
                id="card-prio"
                disabled={!canEdit}
                value={task.priority}
                onChange={(e) => void handleMetadataPatch({ priority: e.target.value as Priority })}
                className="flex-1 px-2.5 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs"
              >
                <option value="LOW">LOW</option>
                <option value="MEDIUM">MEDIUM</option>
                <option value="HIGH">HIGH</option>
                <option value="URGENT">URGENT</option>
              </select>
              <PriorityBadge priority={task.priority} />
            </div>
          </div>

          <div className="grid grid-cols-2 gap-2">
            <div>
              <label htmlFor="card-est" className="block text-[11px] font-bold text-[#6B5848] mb-1">
                Ước lượng (giờ)
              </label>
              <input
                id="card-est"
                type="number"
                step="0.5"
                min={0.5}
                disabled={!canEdit}
                value={task.estimateHours ?? ''}
                onChange={(e) =>
                  void handleMetadataPatch({
                    estimateHours: e.target.value ? Number(e.target.value) : null,
                  })
                }
                className="w-full px-2.5 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs font-mono-code"
              />
            </div>
            <div>
              <label htmlFor="card-due" className="block text-[11px] font-bold text-[#6B5848] mb-1">
                Hạn chót
              </label>
              <input
                id="card-due"
                type="date"
                disabled={!canEdit}
                value={task.dueDate ? task.dueDate.slice(0, 10) : ''}
                onChange={(e) =>
                  void handleMetadataPatch({
                    dueDate: e.target.value ? new Date(e.target.value).toISOString() : null,
                  })
                }
                className="w-full px-2 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs"
              />
            </div>
          </div>

          {canEdit && (
            <div className="pt-3 border-t border-[#CBB697] space-y-2">
              {!task.isBlocked && (
                <div>
                  <input
                    type="text"
                    aria-label="Lý do Blocked"
                    value={blockedReasonDraft}
                    onChange={(e) => {
                      setBlockedReasonDraft(e.target.value)
                      if (blockedError) setBlockedError(null)
                    }}
                    placeholder="Lý do Blocked (tối thiểu 5 ký tự)..."
                    aria-invalid={Boolean(blockedError)}
                    className="w-full px-2.5 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs"
                  />
                  {blockedError && (
                    <p role="alert" className="text-[11px] text-[#B91C1C] mt-1">
                      {blockedError}
                    </p>
                  )}
                </div>
              )}
              <WoodyButton
                type="button"
                variant={task.isBlocked ? 'secondary' : 'danger'}
                size="sm"
                className="w-full"
                onClick={() => void handleToggleBlocked()}
              >
                <AlertOctagon className="w-3.5 h-3.5" aria-hidden="true" />
                {task.isBlocked ? 'Gỡ cờ Blocked' : 'Gắn cờ Blocked'}
              </WoodyButton>
            </div>
          )}

          {task.createdByAi && (
            <div className="flex items-center gap-1.5 text-[11px] text-[#B45309] bg-[#FEF3C7] px-2.5 py-1.5 rounded-lg border border-[#F59E0B]/30">
              <Sparkles className="w-3.5 h-3.5 shrink-0" aria-hidden="true" />
              <span>Sinh từ AI Story Breakdown</span>
            </div>
          )}
        </div>
      </div>
    </WoodyModal>
  )
}
