import { useEffect, useMemo, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { AlertOctagon, ArrowUpRight, CalendarClock, CheckCircle2, Filter, Search } from 'lucide-react'
import { useSelector } from 'react-redux'
import type { RootState } from '../../store'
import { PriorityBadge, WoodyButton } from '../../components/ui/WoodyPrimitives'
import { EmptyState, TaskListSkeleton } from '../../components/ui/LoadingAndEmpty'
import { useToast } from '../../components/ui/toastContext'
import { extractApiError } from '../../lib/apiError'
import { fetchMyTasksApi, type MyTaskItemDto } from '../board/boardApi'

type FilterMode = 'ALL' | 'OVERDUE' | 'BLOCKED' | 'URGENT_HIGH'

export function MyTasksPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const toast = useToast()

  const user = useSelector((s: RootState) => s.auth.user)
  const accessToken = useSelector((s: RootState) => s.auth.accessToken)
  const tasks = useSelector((s: RootState) => s.kancrew.tasks)
  const projects = useSelector((s: RootState) => s.kancrew.projects)
  const columns = useSelector((s: RootState) => s.kancrew.columns)

  const useLiveApi = Boolean(accessToken && accessToken !== 'draft-demo-jwt')
  const rawFilter = searchParams.get('filter')
  const filterMode: FilterMode =
    rawFilter === 'OVERDUE' || rawFilter === 'BLOCKED' || rawFilter === 'URGENT_HIGH'
      ? rawFilter
      : 'ALL'
  const query = searchParams.get('q') ?? ''
  const [page, setPage] = useState(0)

  const [liveItems, setLiveItems] = useState<MyTaskItemDto[] | null>(null)
  const [totalPages, setTotalPages] = useState(1)
  const [loading, setLoading] = useState(useLiveApi)
  const [nowMs] = useState(() => Date.now())

  useEffect(() => {
    if (!useLiveApi) return
    let active = true
    fetchMyTasksApi({ filter: filterMode, q: query || undefined, page, size: 20 })
      .then((res) => {
        if (!active) return
        setLiveItems(res.content)
        setTotalPages(Math.max(1, res.totalPages))
      })
      .catch((err) => {
        if (!active) return
        toast.error('Không thể tải My Tasks', extractApiError(err).message)
      })
      .finally(() => {
        if (active) setLoading(false)
      })
    return () => {
      active = false
    }
  }, [useLiveApi, filterMode, query, page, toast])

  const updateParam = (key: string, val: string | null) => {
    setPage(0)
    setSearchParams(
      (prev) => {
        const next = new URLSearchParams(prev)
        if (!val || (key === 'filter' && val === 'ALL')) {
          next.delete(key)
        } else {
          next.set(key, val)
        }
        return next
      },
      { replace: true },
    )
  }

  const displayedTasks: MyTaskItemDto[] = useMemo(() => {
    if (useLiveApi) {
      return liveItems ?? []
    }
    return tasks
      .filter((t) => t.assigneeId === user?.id)
      .filter((t) => {
        if (query.trim()) {
          const qLower = query.trim().toLowerCase()
          if (!t.title.toLowerCase().includes(qLower) && !t.taskKey.toLowerCase().includes(qLower)) {
            return false
          }
        }
        if (filterMode === 'BLOCKED') return t.isBlocked
        if (filterMode === 'OVERDUE') {
          return t.dueDate && new Date(t.dueDate).getTime() < nowMs && !t.completedAt
        }
        if (filterMode === 'URGENT_HIGH') return t.priority === 'URGENT' || t.priority === 'HIGH'
        return true
      })
      .map((t) => {
        const proj = projects.find((p) => p.id === t.projectId)
        const col = columns.find((c) => c.id === t.columnId)
        return {
          id: t.id,
          projectId: t.projectId,
          projectName: proj?.name ?? 'Project',
          projectKeyPrefix: proj?.keyPrefix ?? 'KC',
          columnId: t.columnId,
          columnName: col?.name ?? 'Column',
          isDoneColumn: Boolean(col?.isDoneColumn),
          taskKey: t.taskKey,
          title: t.title,
          priority: t.priority,
          dueDate: t.dueDate ?? null,
          estimateHours: t.estimateHours ?? null,
          isBlocked: t.isBlocked,
          blockedReason: t.blockedReason ?? null,
          movedToColumnAt: t.movedToColumnAt,
          completedAt: t.completedAt ?? null,
        }
      })
  }, [useLiveApi, liveItems, tasks, user?.id, query, filterMode, nowMs, projects, columns])

  return (
    <div className="p-6 max-w-6xl mx-auto space-y-6">
      <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-[#2C1E16]">Công việc của tôi (My Tasks)</h1>
          <p className="text-sm text-[#6B5848] mt-0.5">
            Tổng hợp các task được giao cho{' '}
            <span className="font-mono-code font-semibold text-[#2C1E16]">@{user?.username}</span> trên toàn bộ
            dự án.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          <div className="relative">
            <Search className="w-3.5 h-3.5 text-[#6B5848] absolute left-3 top-1/2 -translate-y-1/2" aria-hidden="true" />
            <input
              type="text"
              aria-label="Tìm task của tôi"
              value={query}
              onChange={(e) => updateParam('q', e.target.value || null)}
              placeholder="Tìm mã hoặc tiêu đề..."
              className="pl-8 pr-3 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs focus:outline-none focus:border-[#D97706]"
            />
          </div>

          <div className="flex items-center gap-1.5 bg-[#DFD0B8] p-1 rounded-xl border border-[#CBB697]">
            <Filter className="w-4 h-4 text-[#6B5848] ml-2" aria-hidden="true" />
            {(
              [
                { id: 'ALL', label: 'Tất cả' },
                { id: 'OVERDUE', label: 'Quá hạn' },
                { id: 'BLOCKED', label: 'Blocked' },
                { id: 'URGENT_HIGH', label: 'Urgent / High' },
              ] as const
            ).map((tab) => (
              <button
                key={tab.id}
                type="button"
                onClick={() => updateParam('filter', tab.id)}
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
      </div>

      <div className="wood-panel rounded-xl overflow-hidden">
        {loading ? (
          <TaskListSkeleton rows={5} />
        ) : displayedTasks.length === 0 ? (
          <EmptyState
            icon={CheckCircle2}
            tone="success"
            title="Không có task nào khớp bộ lọc hiện tại"
            description="Thử đặt lại bộ lọc để xem các công việc khác."
            action={
              filterMode !== 'ALL' || query ? (
                <WoodyButton
                  variant="secondary"
                  size="sm"
                  onClick={() => setSearchParams({}, { replace: true })}
                >
                  Xem tất cả công việc
                </WoodyButton>
              ) : undefined
            }
          />
        ) : (
          <div className="divide-y divide-[#E6DAC6]">
            {displayedTasks.map((task) => {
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
                        {task.projectName} · {task.columnName}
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
                      to={`/projects/${task.projectId}/board?task=${task.id}`}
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

      {useLiveApi && totalPages > 1 && (
        <div className="flex items-center justify-end gap-2">
          <WoodyButton size="sm" variant="secondary" disabled={page <= 0} onClick={() => setPage((p) => p - 1)}>
            Trang trước
          </WoodyButton>
          <span className="text-xs font-mono-code text-[#6B5848]">
            {page + 1} / {totalPages}
          </span>
          <WoodyButton
            size="sm"
            variant="secondary"
            disabled={page + 1 >= totalPages}
            onClick={() => setPage((p) => p + 1)}
          >
            Trang sau
          </WoodyButton>
        </div>
      )}
    </div>
  )
}
