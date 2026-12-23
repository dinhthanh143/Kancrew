import { useState } from 'react'
import { useSortable } from '@dnd-kit/sortable'
import { CSS } from '@dnd-kit/utilities'
import {
  AlertOctagon,
  ArrowLeft,
  ArrowRight,
  CalendarClock,
  CheckSquare,
  Clock,
  MessageSquare,
  Sparkles,
} from 'lucide-react'
import type { Priority, TaskCard } from '../../types/kancrew'
import { Avatar, PriorityBadge } from '../../components/ui/WoodyPrimitives'

const priorityBarColors: Record<Priority, string> = {
  URGENT: 'bg-[#B91C1C]',
  HIGH: 'bg-[#EA580C]',
  MEDIUM: 'bg-[#D97706]',
  LOW: 'bg-[#78716C]',
}

export interface CardAssigneeDisplay {
  username: string
  fullName: string
}

export function TaskCardItem({
  task,
  assignee,
  isDoneColumn,
  disabledDrag,
  onClick,
  onMovePrevColumn,
  onMoveNextColumn,
}: {
  task: TaskCard
  assignee?: CardAssigneeDisplay
  isDoneColumn: boolean
  disabledDrag: boolean
  onClick: () => void
  onMovePrevColumn?: () => void
  onMoveNextColumn?: () => void
}) {
  const { attributes, listeners, setNodeRef, transform, transition, isDragging } = useSortable({
    id: task.id,
    disabled: disabledDrag,
  })

  const style = {
    transform: CSS.Transform.toString(transform),
    transition,
  }

  const [nowMs] = useState(() => Date.now())

  const agingDays = Math.max(
    0,
    Math.floor((nowMs - new Date(task.movedToColumnAt).getTime()) / 86400_000),
  )

  const isOverdue = Boolean(
    task.dueDate && new Date(task.dueDate).getTime() < nowMs && !isDoneColumn,
  )

  const doneSubs = task.subtasks.filter((s) => s.isCompleted).length

  return (
    <div
      ref={setNodeRef}
      style={style}
      {...attributes}
      {...listeners}
      onClick={onClick}
      onKeyDown={(e) => {
        if (e.key === 'Enter' || e.key === ' ') {
          e.preventDefault()
          onClick()
        }
      }}
      aria-label={`Mở thẻ ${task.taskKey}: ${task.title}`}
      className={`relative rounded-lg overflow-hidden select-none cursor-pointer transition-all focus-visible:outline-2 focus-visible:outline-[#D97706] ${
        task.isBlocked
          ? 'bg-[#FEF2F2] border border-[#FCA5A5] shadow-sm'
          : 'wood-card'
      } ${isDragging ? 'rotate-1 shadow-xl opacity-95 z-50 scale-[1.02]' : ''}`}
    >
      {/* 3px Left Priority Indicator */}
      <div className={`absolute left-0 top-0 bottom-0 w-[3px] ${priorityBarColors[task.priority]}`} />

      <div className="p-3 pl-3.5 space-y-2">
        {/* Top Row: Key + Badges */}
        <div className="flex items-center justify-between gap-1.5 flex-wrap">
          <div className="flex items-center gap-1.5">
            <span className="font-mono-code text-[11px] font-bold text-[#6B5848]">
              {task.taskKey}
            </span>
            <PriorityBadge priority={task.priority} />
          </div>

          <div className="flex items-center gap-1">
            {task.createdByAi && (
              <span
                title="Tạo bởi AI Story Breakdown"
                className="inline-flex items-center gap-0.5 px-1.5 py-0.5 rounded bg-[#FEF3C7] text-[#B45309] text-[10px] font-semibold border border-[#F59E0B]/30"
              >
                <Sparkles className="w-2.5 h-2.5" aria-hidden="true" />
                AI
              </span>
            )}
            {task.isBlocked && (
              <span
                title={task.blockedReason || 'Đang bị tắc'}
                className="inline-flex items-center gap-0.5 px-1.5 py-0.5 rounded bg-[#B91C1C] text-white text-[10px] font-semibold"
              >
                <AlertOctagon className="w-2.5 h-2.5" aria-hidden="true" />
                Blocked
              </span>
            )}
          </div>
        </div>

        {/* Title */}
        <p className="text-sm font-semibold text-[#2C1E16] leading-snug">{task.title}</p>

        {/* Blocked Reason Preview */}
        {task.isBlocked && task.blockedReason && (
          <p className="text-[11px] text-[#B91C1C] bg-white/80 rounded px-2 py-1 border border-[#FCA5A5]/60 line-clamp-2">
            {task.blockedReason}
          </p>
        )}

        {/* Footer Metadata + Accessible Keyboard Move Controls */}
        <div className="flex items-center justify-between gap-2 pt-1 text-[11px] text-[#6B5848]">
          <div className="flex items-center gap-2 flex-wrap">
            {task.dueDate && (
              <span
                className={`inline-flex items-center gap-1 ${
                  isOverdue ? 'text-[#B91C1C] font-semibold' : ''
                }`}
              >
                <CalendarClock className="w-3 h-3" aria-hidden="true" />
                {new Date(task.dueDate).toLocaleDateString('vi-VN', {
                  day: '2-digit',
                  month: '2-digit',
                })}
              </span>
            )}

            {task.subtasks.length > 0 && (
              <span className="inline-flex items-center gap-1 font-mono-code">
                <CheckSquare className="w-3 h-3" aria-hidden="true" />
                {doneSubs}/{task.subtasks.length}
              </span>
            )}

            {task.comments.length > 0 && (
              <span className="inline-flex items-center gap-0.5 font-mono-code">
                <MessageSquare className="w-3 h-3" aria-hidden="true" />
                {task.comments.length}
              </span>
            )}

            {!isDoneColumn && agingDays >= 3 && (
              <span
                title={`Nằm ở cột này ${agingDays} ngày`}
                className={`inline-flex items-center gap-0.5 px-1.5 py-0.5 rounded font-mono-code text-[10px] font-semibold ${
                  agingDays > 7
                    ? 'bg-[#FEE2E2] text-[#B91C1C]'
                    : 'bg-[#FEF3C7] text-[#B45309]'
                }`}
              >
                <Clock className="w-2.5 h-2.5" aria-hidden="true" />
                {agingDays}d
              </span>
            )}
          </div>

          <div className="flex items-center gap-1 shrink-0">
            {!disabledDrag && onMovePrevColumn && (
              <button
                type="button"
                aria-label={`Chuyển ${task.taskKey} sang cột trước`}
                title="Chuyển sang cột trước"
                onPointerDown={(e) => e.stopPropagation()}
                onClick={(e) => {
                  e.stopPropagation()
                  onMovePrevColumn()
                }}
                onKeyDown={(e) => e.stopPropagation()}
                className="p-1 rounded bg-[#EFE6D5] hover:bg-[#DFD0B8] text-[#5D4037] border border-[#CBB697] cursor-pointer"
              >
                <ArrowLeft className="w-3 h-3" aria-hidden="true" />
              </button>
            )}
            {!disabledDrag && onMoveNextColumn && (
              <button
                type="button"
                aria-label={`Chuyển ${task.taskKey} sang cột tiếp theo`}
                title="Chuyển sang cột tiếp theo"
                onPointerDown={(e) => e.stopPropagation()}
                onClick={(e) => {
                  e.stopPropagation()
                  onMoveNextColumn()
                }}
                onKeyDown={(e) => e.stopPropagation()}
                className="p-1 rounded bg-[#EFE6D5] hover:bg-[#DFD0B8] text-[#5D4037] border border-[#CBB697] cursor-pointer"
              >
                <ArrowRight className="w-3 h-3" aria-hidden="true" />
              </button>
            )}
            {assignee && <Avatar name={assignee.fullName} username={assignee.username} size="sm" />}
          </div>
        </div>
      </div>
    </div>
  )
}
