import { useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { AlertOctagon, ArrowUpRight, CalendarClock, CheckCircle2, Filter } from 'lucide-react'
import { useSelector } from 'react-redux'
import type { RootState } from '../../store'
import { PriorityBadge, WoodyButton } from '../../components/ui/WoodyPrimitives'
import { EmptyState } from '../../components/ui/LoadingAndEmpty'

export function MyTasksPage() {
  const user = useSelector((s: RootState) => s.auth.user)
  const tasks = useSelector((s: RootState) => s.kancrew.tasks)
  const projects = useSelector((s: RootState) => s.kancrew.projects)
  const columns = useSelector((s: RootState) => s.kancrew.columns)

  const [filterMode, setFilterMode] = useState<'ALL' | 'OVERDUE' | 'BLOCKED' | 'URGENT_HIGH'>('ALL')
  const [nowMs] = useState(() => Date.now())

  const myTasks = useMemo(() => {
    return tasks
      .filter((t) => t.assigneeId === user?.id)
      .filter((t) => {
        if (filterMode === 'BLOCKED') return t.isBlocked
        if (filterMode === 'OVERDUE') {
          return t.dueDate && new Date(t.dueDate).getTime() < nowMs && !t.completedAt
        }
        if (filterMode === 'URGENT_HIGH') return t.priority === 'URGENT' || t.priority === 'HIGH'
        return true
      })
  }, [tasks, user?.id, filterMode, nowMs])

  const getProjectName = (projectId: string) =>
    projects.find((p) => p.id === projectId)?.name ?? 'Project'

  const getColumnName = (columnId: string) =>
    columns.find((c) => c.id === columnId)?.name ?? 'Column'

  return (
    <div className="p-6 max-w-6xl mx-auto space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-[#2C1E16]">Công việc của tôi (My Tasks)</h1>
          <p className="text-sm text-[#6B5848] mt-0.5">
            Tổng hợp các task được giao cho{' '}
            <span className="font-mono-code font-semibold text-[#2C1E16]">@{user?.username}</span> trên toàn bộ
            dự án.
          </p>
        </div>

        <div className="flex items-center gap-1.5 bg-[#DFD0B8] p-1 rounded-xl border border-[#CBB697]">
          <Filter className="w-4 h-4 text-[#6B5848] ml-2" aria-hidden="true" />
          {[
            { id: 'ALL', label: 'Tất cả' },
            { id: 'OVERDUE', label: 'Quá hạn' },
            { id: 'BLOCKED', label: 'Blocked' },
            { id: 'URGENT_HIGH', label: 'Urgent / High' },
          ].map((tab) => (
            <button
              key={tab.id}
              type="button"
              onClick={() => setFilterMode(tab.id as typeof filterMode)}
              className={`px-3 py-1.5 rounded-lg text-xs font-semibold transition-colors cursor-pointer ${
                filterMode === tab.id
                  ? 'bg-[#3E2723] text-[#FDF8F0]'
                  : 'text-[#2C1E16] hover:bg-[#EFE6D5]'
              }`}
            >
              {tab.label}
            </button>
          ))}
        </div>
      </div>

      <div className="wood-panel rounded-xl overflow-hidden">
        {myTasks.length === 0 ? (
          <EmptyState
            icon={CheckCircle2}
            tone="success"
            title="Không có task nào khớp bộ lọc hiện tại"
            description="Thử đặt lại bộ lọc hoặc chuyển tài khoản Demo ở Topbar để xem các công việc khác."
            action={
              filterMode !== 'ALL' ? (
                <WoodyButton variant="secondary" size="sm" onClick={() => setFilterMode('ALL')}>
                  Xem tất cả công việc
                </WoodyButton>
              ) : undefined
            }
          />
        ) : (
          <div className="divide-y divide-[#E6DAC6]">
            {myTasks.map((task) => {
              const isOverdue =
                task.dueDate && new Date(task.dueDate).getTime() < nowMs && !task.completedAt
              return (
                <div
                  key={task.id}
                  className="p-4 hover:bg-[#FAF5EB] transition-colors flex flex-col sm:flex-row sm:items-center justify-between gap-3"
                >
                  <div className="space-y-1.5">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-mono-code text-xs font-bold px-2 py-0.5 rounded bg-[#EFE6D5] text-[#5D4037] border border-[#CBB697]">
                        {task.taskKey}
                      </span>
                      <PriorityBadge priority={task.priority} />
                      <span className="text-xs px-2 py-0.5 rounded bg-[#DFD0B8]/60 text-[#2C1E16] font-medium">
                        {getProjectName(task.projectId)} · {getColumnName(task.columnId)}
                      </span>
                      {task.isBlocked && (
                        <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded text-[11px] font-semibold bg-[#FEF2F2] text-[#B91C1C] border border-[#FCA5A5]">
                          <AlertOctagon className="w-3 h-3" aria-hidden="true" />
                          Blocked
                        </span>
                      )}
                    </div>
                    <p className="text-sm font-semibold text-[#2C1E16]">{task.title}</p>
                    {task.blockedReason && (
                      <p className="text-xs text-[#B91C1C]">Lý do tắc: {task.blockedReason}</p>
                    )}
                  </div>

                  <div className="flex items-center gap-4 shrink-0">
                    {task.dueDate && (
                      <span
                        className={`inline-flex items-center gap-1 text-xs font-medium ${
                          isOverdue ? 'text-[#B91C1C] font-semibold' : 'text-[#6B5848]'
                        }`}
                      >
                        <CalendarClock className="w-3.5 h-3.5" aria-hidden="true" />
                        {new Date(task.dueDate).toLocaleDateString('vi-VN')}
                      </span>
                    )}
                    <Link
                      to={`/projects/${task.projectId}/board`}
                      className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg bg-[#EFE6D5] hover:bg-[#DFD0B8] text-[#2C1E16] text-xs font-semibold border border-[#CBB697]"
                    >
                      Mở Board
                      <ArrowUpRight className="w-3.5 h-3.5" aria-hidden="true" />
                    </Link>
                  </div>
                </div>
              )
            })}
          </div>
        )}
      </div>
    </div>
  )
}
