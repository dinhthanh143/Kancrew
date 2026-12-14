import React, { useState } from 'react'
import { AlertOctagon, CheckSquare, Clock, MessageSquare, Plus, Send, Sparkles } from 'lucide-react'
import { useDispatch, useSelector } from 'react-redux'
import type { RootState } from '../../store'
import { addComment, addSubtask, toggleSubtask, updateTask } from '../../store/kancrewSlice'
import type { Priority, TaskCard } from '../../types/kancrew'
import { Avatar, PriorityBadge, WoodyButton, WoodyModal } from '../../components/ui/WoodyPrimitives'

export function CardDetailModal({
  task,
  canEdit,
  onClose,
}: {
  task: TaskCard | null
  canEdit: boolean
  onClose: () => void
}) {
  const dispatch = useDispatch()
  const user = useSelector((s: RootState) => s.auth.user)
  const users = useSelector((s: RootState) => s.kancrew.users)
  const columns = useSelector((s: RootState) => s.kancrew.columns)
  const activityLogs = useSelector((s: RootState) => s.kancrew.activityLogs)

  const [newSubtask, setNewSubtask] = useState('')
  const [newComment, setNewComment] = useState('')
  const [blockedReasonDraft, setBlockedReasonDraft] = useState('')

  if (!task) return null

  const projectColumns = columns.filter((c) => c.projectId === task.projectId)
  const taskLogs = activityLogs.filter((l) => l.taskId === task.id)

  const handleToggleBlocked = () => {
    if (!canEdit) return
    if (!task.isBlocked) {
      const reason = blockedReasonDraft.trim() || 'Đang chờ xác nhận thông tin từ thành viên liên quan.'
      dispatch(updateTask({ id: task.id, isBlocked: true, blockedReason: reason }))
    } else {
      dispatch(updateTask({ id: task.id, isBlocked: false, blockedReason: null }))
    }
  }

  const handleAddSubtask = (e: React.FormEvent) => {
    e.preventDefault()
    if (!newSubtask.trim() || !canEdit) return
    dispatch(addSubtask({ taskId: task.id, title: newSubtask.trim() }))
    setNewSubtask('')
  }

  const handleAddComment = (e: React.FormEvent) => {
    e.preventDefault()
    if (!newComment.trim() || !canEdit || !user) return
    dispatch(
      addComment({
        taskId: task.id,
        userId: user.id,
        username: user.username,
        fullName: user.fullName,
        content: newComment.trim(),
      }),
    )
    setNewComment('')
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

          {/* Description */}
          <div>
            <label htmlFor="card-desc" className="block text-xs font-bold uppercase tracking-wider text-[#6B5848] mb-1.5">
              Mô tả (Markdown)
            </label>
            <textarea
              id="card-desc"
              rows={3}
              disabled={!canEdit}
              value={task.description}
              onChange={(e) => dispatch(updateTask({ id: task.id, description: e.target.value }))}
              className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm text-[#2C1E16] focus:outline-none focus:border-[#D97706] disabled:bg-[#F5F0E6]"
            />
          </div>

          {/* Subtasks */}
          <div className="space-y-2.5">
            <div className="flex items-center justify-between">
              <h3 className="text-xs font-bold uppercase tracking-wider text-[#6B5848] flex items-center gap-1.5">
                <CheckSquare className="w-4 h-4" aria-hidden="true" />
                Subtasks ({task.subtasks.filter((s) => s.isCompleted).length}/{task.subtasks.length})
              </h3>
            </div>
            <div className="space-y-1.5">
              {task.subtasks.map((sub) => (
                <label
                  key={sub.id}
                  className="flex items-center gap-2.5 p-2 rounded-lg bg-[#FAF5EB] border border-[#E6DAC6] cursor-pointer"
                >
                  <input
                    type="checkbox"
                    disabled={!canEdit}
                    checked={sub.isCompleted}
                    onChange={() => dispatch(toggleSubtask({ taskId: task.id, subtaskId: sub.id }))}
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
              <form onSubmit={handleAddSubtask} className="flex gap-2">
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
              {task.comments.length === 0 ? (
                <p className="text-xs text-[#9A8674]">Chưa có bình luận nào.</p>
              ) : (
                task.comments.map((c) => (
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
              <form onSubmit={handleAddComment} className="flex gap-2">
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
                  {log.detail}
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
              onChange={(e) =>
                dispatch(
                  updateTask({
                    id: task.id,
                    columnId: e.target.value,
                    movedToColumnAt: new Date().toISOString(),
                  }),
                )
              }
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
              onChange={(e) =>
                dispatch(updateTask({ id: task.id, assigneeId: e.target.value || null }))
              }
              className="w-full px-2.5 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs"
            >
              <option value="">Chưa gán</option>
              {users.map((u) => (
                <option key={u.id} value={u.id}>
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
                onChange={(e) =>
                  dispatch(updateTask({ id: task.id, priority: e.target.value as Priority }))
                }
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
                disabled={!canEdit}
                value={task.estimateHours ?? ''}
                onChange={(e) =>
                  dispatch(
                    updateTask({
                      id: task.id,
                      estimateHours: e.target.value ? Number(e.target.value) : null,
                    }),
                  )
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
                  dispatch(
                    updateTask({
                      id: task.id,
                      dueDate: e.target.value ? new Date(e.target.value).toISOString() : null,
                    }),
                  )
                }
                className="w-full px-2 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs"
              />
            </div>
          </div>

          {canEdit && (
            <div className="pt-3 border-t border-[#CBB697] space-y-2">
              {!task.isBlocked && (
                <input
                  type="text"
                  value={blockedReasonDraft}
                  onChange={(e) => setBlockedReasonDraft(e.target.value)}
                  placeholder="Lý do Blocked (bắt buộc)..."
                  className="w-full px-2.5 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs"
                />
              )}
              <WoodyButton
                type="button"
                variant={task.isBlocked ? 'secondary' : 'danger'}
                size="sm"
                className="w-full"
                onClick={handleToggleBlocked}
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
