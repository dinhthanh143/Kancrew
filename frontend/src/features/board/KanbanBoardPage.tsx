import React, { useEffect, useMemo, useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router-dom'
import {
  DndContext,
  KeyboardSensor,
  PointerSensor,
  closestCorners,
  useDroppable,
  useSensor,
  useSensors,
  type DragEndEvent,
} from '@dnd-kit/core'
import {
  SortableContext,
  sortableKeyboardCoordinates,
  verticalListSortingStrategy,
} from '@dnd-kit/sortable'
import {
  AlertTriangle,
  BarChart3,
  Bot,
  CheckCircle2,
  FileSpreadsheet,
  Lock,
  Plus,
  RotateCcw,
  Search,
  Settings,
  Sparkles,
  Upload,
} from 'lucide-react'
import { useDispatch, useSelector } from 'react-redux'
import type { RootState } from '../../store'
import { addColumn, addTask, moveTask } from '../../store/kancrewSlice'
import type { KanbanColumn, Priority, Project, ProjectMember, TaskCard } from '../../types/kancrew'
import { RoleBadge, WoodyButton, WoodyModal } from '../../components/ui/WoodyPrimitives'
import { BoardSkeleton } from '../../components/ui/LoadingAndEmpty'
import { useToast } from '../../components/ui/toastContext'
import { extractApiError } from '../../lib/apiError'
import { fetchProjectMembers } from '../workspace/workspaceApi'
import { TaskCardItem, type CardAssigneeDisplay } from './TaskCardItem'
import { CardDetailModal, type ModalAssigneeOption } from './CardDetailModal'
import { AiBreakdownModal } from './AiBreakdownModal'
import { WeeklyReportModal } from './WeeklyReportModal'
import { FlowMetricsModal } from './FlowMetricsModal'
import { ImportBoardModal } from './ImportBoardModal'
import { CopilotDrawer } from './CopilotDrawer'
import { applyOptimisticTaskMove } from './boardOptimistic'
import {
  createColumnApi,
  createTaskApi,
  fetchColumnsApi,
  fetchProjectDetailApi,
  fetchTasksApi,
  moveTaskApi,
} from './boardApi'

function DroppableColumn({
  column,
  columnIndex,
  allColumns,
  tasks,
  assigneeLookup,
  canEdit,
  onSelectTask,
  onQuickAddTask,
  onMoveTask,
}: {
  column: KanbanColumn
  columnIndex: number
  allColumns: KanbanColumn[]
  tasks: TaskCard[]
  assigneeLookup: Map<string, CardAssigneeDisplay>
  canEdit: boolean
  onSelectTask: (task: TaskCard) => void
  onQuickAddTask: (columnId: string) => void
  onMoveTask: (taskId: string, targetColumnId: string) => void
}) {
  const { setNodeRef, isOver } = useDroppable({ id: column.id })
  const count = tasks.length
  const isAtWip = column.wipLimit !== null && count === column.wipLimit
  const isOverWip = column.wipLimit !== null && count > column.wipLimit

  const prevCol = columnIndex > 0 ? allColumns[columnIndex - 1] : null
  const nextCol = columnIndex < allColumns.length - 1 ? allColumns[columnIndex + 1] : null

  return (
    <div
      ref={setNodeRef}
      className={`wood-column w-80 shrink-0 rounded-xl flex flex-col max-h-full transition-colors ${
        isOver ? 'ring-2 ring-[#D97706]' : ''
      }`}
    >
      {/* Column Header with WIP Limit */}
      <div
        className={`px-3.5 py-3 rounded-t-xl border-b flex items-center justify-between gap-2 ${
          isOverWip
            ? 'bg-[#FEE2E2] border-[#FCA5A5]'
            : isAtWip
              ? 'bg-[#FEF3C7] border-[#F59E0B]/50'
              : 'border-[#CBB697]'
        }`}
      >
        <div className="flex items-center gap-2 min-w-0">
          {column.isDoneColumn && (
            <CheckCircle2 className="w-4 h-4 text-[#3F6212] shrink-0" aria-hidden="true" />
          )}
          {isOverWip && (
            <AlertTriangle className="w-4 h-4 text-[#B91C1C] shrink-0 animate-pulse" aria-hidden="true" />
          )}
          <h2 className="font-bold text-sm text-[#2C1E16] truncate">{column.name}</h2>
        </div>

        <span
          className={`font-mono-code text-xs font-bold px-2 py-0.5 rounded-md ${
            isOverWip
              ? 'bg-[#B91C1C] text-white'
              : isAtWip
                ? 'bg-[#D97706] text-white'
                : 'bg-[#EFE6D5] text-[#6B5848] border border-[#CBB697]'
          }`}
        >
          {column.wipLimit !== null ? `${count} / ${column.wipLimit}` : count}
        </span>
      </div>

      {/* Cards List */}
      <div className="p-2.5 space-y-2.5 overflow-y-auto wood-scroll flex-1 min-h-[120px]">
        <SortableContext items={tasks.map((t) => t.id)} strategy={verticalListSortingStrategy}>
          {tasks.map((task) => (
            <TaskCardItem
              key={task.id}
              task={task}
              assignee={task.assigneeId ? assigneeLookup.get(task.assigneeId) : undefined}
              isDoneColumn={column.isDoneColumn}
              disabledDrag={!canEdit}
              onClick={() => onSelectTask(task)}
              onMovePrevColumn={prevCol ? () => onMoveTask(task.id, prevCol.id) : undefined}
              onMoveNextColumn={nextCol ? () => onMoveTask(task.id, nextCol.id) : undefined}
            />
          ))}
        </SortableContext>
      </div>

      {/* Add Card Footer */}
      {canEdit && (
        <div className="p-2.5 pt-1">
          <button
            type="button"
            onClick={() => onQuickAddTask(column.id)}
            className="w-full py-1.5 px-2.5 rounded-lg text-xs font-medium text-[#6B5848] hover:text-[#2C1E16] hover:bg-[#EFE6D5]/80 flex items-center gap-1.5 cursor-pointer transition-colors"
          >
            <Plus className="w-3.5 h-3.5" aria-hidden="true" />
            Thêm thẻ mới
          </button>
        </div>
      )}
    </div>
  )
}

export function KanbanBoardPage() {
  const { projectId } = useParams<{ projectId: string }>()
  const [searchParams, setSearchParams] = useSearchParams()
  const dispatch = useDispatch()
  const toast = useToast()

  const user = useSelector((s: RootState) => s.auth.user)
  const accessToken = useSelector((s: RootState) => s.auth.accessToken)
  const mockUsers = useSelector((s: RootState) => s.kancrew.users)
  const mockProjects = useSelector((s: RootState) => s.kancrew.projects)
  const mockMembers = useSelector((s: RootState) => s.kancrew.members)
  const mockColumns = useSelector((s: RootState) => s.kancrew.columns)
  const mockTasks = useSelector((s: RootState) => s.kancrew.tasks)

  const useLiveApi = Boolean(accessToken && accessToken !== 'draft-demo-jwt' && projectId)

  const [liveProject, setLiveProject] = useState<Project | null>(null)
  const [liveColumns, setLiveColumns] = useState<KanbanColumn[] | null>(null)
  const [liveTasks, setLiveTasks] = useState<TaskCard[] | null>(null)
  const [liveMembers, setLiveMembers] = useState<ProjectMember[] | null>(null)
  const [loading, setLoading] = useState(useLiveApi)
  const [reloadBoardTick, setReloadBoardTick] = useState(0)

  useEffect(() => {
    if (!useLiveApi || !projectId) return
    let active = true
    Promise.all([
      fetchProjectDetailApi(projectId),
      fetchColumnsApi(projectId),
      fetchTasksApi(projectId),
      fetchProjectMembers(projectId),
    ])
      .then(([proj, cols, tasks, mbrs]) => {
        if (!active) return
        setLiveProject(proj)
        setLiveColumns(cols)
        setLiveTasks(tasks)
        setLiveMembers(mbrs)
      })
      .catch((err) => {
        if (!active) return
        toast.error('Không thể tải bảng Kanban', extractApiError(err).message)
      })
      .finally(() => {
        if (active) setLoading(false)
      })
    return () => {
      active = false
    }
  }, [useLiveApi, projectId, toast, reloadBoardTick])

  const project = useLiveApi
    ? liveProject
    : (mockProjects.find((p) => p.id === projectId) ?? mockProjects[0])

  const columns = useMemo(() => {
    const rawCols = useLiveApi
      ? (liveColumns ?? [])
      : mockColumns.filter((c) => c.projectId === project?.id)
    return [...rawCols].sort((a, b) => a.position - b.position)
  }, [useLiveApi, liveColumns, mockColumns, project?.id])

  const allProjectTasks = useMemo(() => {
    if (useLiveApi) return liveTasks ?? []
    return mockTasks.filter((t) => t.projectId === project?.id)
  }, [useLiveApi, liveTasks, mockTasks, project?.id])

  const memberRecord = mockMembers.find(
    (m) => m.projectId === project?.id && m.userId === user?.id,
  )
  const effectiveRole = useLiveApi
    ? (project?.myRole ?? 'VIEWER')
    : (memberRecord?.role ?? project?.myRole ?? 'VIEWER')
  const canEdit = effectiveRole === 'OWNER' || effectiveRole === 'MEMBER'
  const canRunAi =
    effectiveRole === 'OWNER' || (effectiveRole === 'MEMBER' && Boolean(project?.allowMemberAi))

  // URL Query Filter Sync (no duplicate state!)
  const searchText = searchParams.get('q') ?? ''
  const filterUsername = searchParams.get('assignee') ?? ''
  const filterPriority = searchParams.get('priority') ?? ''
  const onlyBlocked = searchParams.get('blocked') === '1'
  const hasActiveFilters = Boolean(searchText || filterUsername || filterPriority || onlyBlocked)

  const updateFilterParam = (key: string, value: string | null) => {
    setSearchParams(
      (prev) => {
        const next = new URLSearchParams(prev)
        if (!value) {
          next.delete(key)
        } else {
          next.set(key, value)
        }
        return next
      },
      { replace: true },
    )
  }

  const clearAllFilters = () => {
    setSearchParams(
      (prev) => {
        const next = new URLSearchParams(prev)
        next.delete('q')
        next.delete('assignee')
        next.delete('priority')
        next.delete('blocked')
        return next
      },
      { replace: true },
    )
  }

  const assigneeOptions: ModalAssigneeOption[] = useMemo(() => {
    if (useLiveApi && liveMembers) {
      return liveMembers.map((m) => ({
        userId: m.userId,
        username: m.username,
        fullName: m.fullName,
      }))
    }
    return mockUsers
      .filter((u) => u.systemRole !== 'SYSTEM_ADMIN')
      .map((u) => ({ userId: u.id, username: u.username, fullName: u.fullName }))
  }, [useLiveApi, liveMembers, mockUsers])

  const assigneeLookup = useMemo(() => {
    const map = new Map<string, CardAssigneeDisplay>()
    assigneeOptions.forEach((opt) => {
      map.set(opt.userId, { username: opt.username, fullName: opt.fullName })
    })
    return map
  }, [assigneeOptions])

  // Modals
  const [selectedTaskId, setSelectedTaskId] = useState<string | null>(searchParams.get('task'))
  const [aiBreakdownOpen, setAiBreakdownOpen] = useState(false)
  const [weeklyReportOpen, setWeeklyReportOpen] = useState(false)
  const [metricsOpen, setMetricsOpen] = useState(false)
  const [copilotOpen, setCopilotOpen] = useState(false)
  const [importOpen, setImportOpen] = useState(searchParams.get('openImport') === '1')
  const [addTaskColId, setAddTaskColId] = useState<string | null>(null)
  const [newTaskTitle, setNewTaskTitle] = useState('')
  const [newTaskPriority, setNewTaskPriority] = useState<Priority>('MEDIUM')
  const [addColOpen, setAddColOpen] = useState(false)
  const [newColName, setNewColName] = useState('')
  const [newColWip, setNewColWip] = useState('')

  const sensors = useSensors(
    useSensor(PointerSensor, { activationConstraint: { distance: 5 } }),
    useSensor(KeyboardSensor, { coordinateGetter: sortableKeyboardCoordinates }),
  )

  const filteredTasks = useMemo(() => {
    return allProjectTasks.filter((t) => {
      if (searchText.trim()) {
        const q = searchText.toLowerCase()
        if (!t.title.toLowerCase().includes(q) && !t.taskKey.toLowerCase().includes(q)) {
          return false
        }
      }
      if (filterUsername) {
        const assignee = t.assigneeId ? assigneeLookup.get(t.assigneeId) : undefined
        if (assignee?.username !== filterUsername) return false
      }
      if (filterPriority && t.priority !== filterPriority) return false
      if (onlyBlocked && !t.isBlocked) return false
      return true
    })
  }, [allProjectTasks, searchText, filterUsername, filterPriority, onlyBlocked, assigneeLookup])

  const selectedTask = allProjectTasks.find((t) => t.id === selectedTaskId) ?? null

  const performOptimisticMove = async (
    taskId: string,
    targetColumnId: string,
    targetPosition?: number,
  ) => {
    if (!canEdit || !project) return
    if (!useLiveApi) {
      dispatch(moveTask({ taskId, targetColumnId, newPosition: targetPosition }))
      return
    }

    const previousSnapshot = liveTasks ?? []
    setLiveTasks((prev) =>
      applyOptimisticTaskMove(prev ?? [], columns, taskId, targetColumnId, targetPosition),
    )

    try {
      const serverUpdated = await moveTaskApi(project.id, taskId, targetColumnId, targetPosition)
      setLiveTasks((prev) =>
        (prev ?? []).map((t) =>
          t.id === serverUpdated.id
            ? { ...serverUpdated, subtasks: t.subtasks, comments: t.comments }
            : t,
        ),
      )
    } catch (err) {
      // Rollback optimistic update cleanly on API error
      setLiveTasks(previousSnapshot)
      toast.error('Di chuyển thẻ thất bại — đã hoàn tác', extractApiError(err).message)
    }
  }

  const handleDragEnd = (event: DragEndEvent) => {
    if (!canEdit) return
    const { active, over } = event
    if (!over) return
    const activeId = String(active.id)
    const overId = String(over.id)

    const isOverColumn = columns.some((c) => c.id === overId)
    if (isOverColumn) {
      void performOptimisticMove(activeId, overId)
      return
    }

    const overTask = allProjectTasks.find((t) => t.id === overId)
    if (overTask && overTask.id !== activeId) {
      void performOptimisticMove(activeId, overTask.columnId, overTask.position)
    }
  }

  const handleCreateTask = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!newTaskTitle.trim() || !addTaskColId || !project) return

    if (!useLiveApi) {
      dispatch(
        addTask({
          projectId: project.id,
          columnId: addTaskColId,
          title: newTaskTitle.trim(),
          priority: newTaskPriority,
          assigneeId: user?.id ?? null,
        }),
      )
      setNewTaskTitle('')
      setAddTaskColId(null)
      return
    }

    try {
      const created = await createTaskApi(project.id, {
        columnId: addTaskColId,
        title: newTaskTitle.trim(),
        priority: newTaskPriority,
        assigneeId: user?.id ?? null,
      })
      setLiveTasks((prev) => [...(prev ?? []), created])
      setNewTaskTitle('')
      setAddTaskColId(null)
      toast.success('Đã tạo thẻ mới', `${created.taskKey}: ${created.title}`)
    } catch (err) {
      toast.error('Không thể tạo thẻ mới', extractApiError(err).message)
    }
  }

  const handleCreateColumn = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!newColName.trim() || !project) return
    const wip = newColWip ? Number(newColWip) : null

    if (!useLiveApi) {
      dispatch(
        addColumn({
          projectId: project.id,
          name: newColName.trim(),
          wipLimit: wip,
        }),
      )
      setNewColName('')
      setNewColWip('')
      setAddColOpen(false)
      return
    }

    try {
      const created = await createColumnApi(project.id, {
        name: newColName.trim(),
        wipLimit: wip,
        isDoneColumn: false,
      })
      setLiveColumns((prev) => [...(prev ?? []), created])
      setNewColName('')
      setNewColWip('')
      setAddColOpen(false)
      toast.success('Đã thêm cột mới', created.name)
    } catch (err) {
      toast.error('Không thể thêm cột', extractApiError(err).message)
    }
  }

  if (loading) {
    return (
      <div className="p-5">
        <BoardSkeleton />
      </div>
    )
  }

  if (!project) return null

  return (
    <div className="h-[calc(100vh-3.5rem)] flex flex-col">
      {/* Board Sub-header */}
      <div className="px-5 py-3 bg-[#EFE6D5]/90 border-b border-[#CBB697] flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-2.5 flex-wrap">
          <span className="font-mono-code text-xs font-bold px-2 py-0.5 rounded bg-[#3E2723] text-[#FDF8F0]">
            {project.keyPrefix}
          </span>
          <h1 className="text-lg font-bold text-[#2C1E16]">{project.name}</h1>
          <RoleBadge role={effectiveRole} />
          {!canEdit && (
            <span className="inline-flex items-center gap-1 text-xs text-[#6B5848] bg-[#DFD0B8] px-2 py-0.5 rounded-md">
              <Lock className="w-3 h-3" aria-hidden="true" />
              Chỉ xem
            </span>
          )}
        </div>

        {/* Action Toolbar */}
        <div className="flex flex-wrap items-center gap-2">
          {canRunAi && (
            <WoodyButton size="sm" variant="primary" onClick={() => setAiBreakdownOpen(true)}>
              <Sparkles className="w-3.5 h-3.5" aria-hidden="true" />
              AI Chia Task
            </WoodyButton>
          )}
          <WoodyButton size="sm" variant="wood" onClick={() => setWeeklyReportOpen(true)}>
            <FileSpreadsheet className="w-3.5 h-3.5" aria-hidden="true" />
            Báo cáo tuần AI
          </WoodyButton>
          <WoodyButton size="sm" variant="secondary" onClick={() => setCopilotOpen(true)}>
            <Bot className="w-3.5 h-3.5 text-[#D97706]" aria-hidden="true" />
            Copilot
          </WoodyButton>
          <WoodyButton size="sm" variant="secondary" onClick={() => setMetricsOpen(true)}>
            <BarChart3 className="w-3.5 h-3.5" aria-hidden="true" />
            Flow Metrics
          </WoodyButton>
          {effectiveRole === 'OWNER' && (
            <WoodyButton size="sm" variant="secondary" onClick={() => setImportOpen(true)}>
              <Upload className="w-3.5 h-3.5" aria-hidden="true" />
              Import
            </WoodyButton>
          )}
          {effectiveRole === 'OWNER' && (
            <Link
              to={`/projects/${project.id}/settings`}
              className="inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg bg-[#FFFDF8] hover:bg-[#FAF5EB] text-[#2C1E16] border border-[#CBB697] text-xs font-medium"
            >
              <Settings className="w-3.5 h-3.5" aria-hidden="true" />
              Cài đặt
            </Link>
          )}
        </div>
      </div>

      {/* Search & Filter Bar (URL Query Synced) */}
      <div className="px-5 py-2.5 bg-[#DFD0B8]/45 border-b border-[#CBB697] flex flex-wrap items-center gap-2.5">
        <div className="relative flex-1 min-w-[200px] max-w-xs">
          <Search className="w-3.5 h-3.5 text-[#6B5848] absolute left-3 top-1/2 -translate-y-1/2" aria-hidden="true" />
          <input
            type="text"
            aria-label="Tìm kiếm thẻ theo mã hoặc tiêu đề"
            value={searchText}
            onChange={(e) => updateFilterParam('q', e.target.value || null)}
            placeholder="Tìm theo mã KC-01 hoặc tiêu đề..."
            className="w-full pl-8 pr-3 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs focus:outline-none focus:border-[#D97706]"
          />
        </div>

        <select
          aria-label="Lọc theo thành viên"
          value={filterUsername}
          onChange={(e) => updateFilterParam('assignee', e.target.value || null)}
          className="px-2.5 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs"
        >
          <option value="">Tất cả @username</option>
          {assigneeOptions.map((u) => (
            <option key={u.userId} value={u.username}>
              @{u.username}
            </option>
          ))}
        </select>

        <select
          aria-label="Lọc theo độ ưu tiên"
          value={filterPriority}
          onChange={(e) => updateFilterParam('priority', e.target.value || null)}
          className="px-2.5 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs"
        >
          <option value="">Mọi độ ưu tiên</option>
          <option value="URGENT">URGENT</option>
          <option value="HIGH">HIGH</option>
          <option value="MEDIUM">MEDIUM</option>
          <option value="LOW">LOW</option>
        </select>

        <label className="inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs cursor-pointer">
          <input
            type="checkbox"
            checked={onlyBlocked}
            onChange={(e) => updateFilterParam('blocked', e.target.checked ? '1' : null)}
            className="accent-[#B91C1C]"
          />
          Chỉ xem Blocked
        </label>

        {hasActiveFilters && (
          <button
            type="button"
            onClick={clearAllFilters}
            className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg bg-[#EFE6D5] hover:bg-[#DFD0B8] border border-[#CBB697] text-xs font-medium text-[#5D4037] cursor-pointer"
          >
            <RotateCcw className="w-3 h-3" aria-hidden="true" />
            Xóa bộ lọc
          </button>
        )}
      </div>

      {/* Horizontal Kanban Canvas */}
      <div className="flex-1 overflow-x-auto overflow-y-hidden p-5 wood-scroll">
        <DndContext sensors={sensors} collisionDetection={closestCorners} onDragEnd={handleDragEnd}>
          <div className="flex items-start gap-4 h-full">
            {columns.map((col, idx) => {
              const colTasks = filteredTasks
                .filter((t) => t.columnId === col.id)
                .sort((a, b) => a.position - b.position)
              return (
                <DroppableColumn
                  key={col.id}
                  column={col}
                  columnIndex={idx}
                  allColumns={columns}
                  tasks={colTasks}
                  assigneeLookup={assigneeLookup}
                  canEdit={canEdit}
                  onSelectTask={(t) => setSelectedTaskId(t.id)}
                  onQuickAddTask={(colId) => setAddTaskColId(colId)}
                  onMoveTask={(tId, targetColId) => void performOptimisticMove(tId, targetColId)}
                />
              )
            })}

            {effectiveRole === 'OWNER' && (
              <button
                type="button"
                onClick={() => setAddColOpen(true)}
                className="w-72 shrink-0 py-3 px-4 rounded-xl border-2 border-dashed border-[#CBB697] bg-[#DFD0B8]/35 hover:bg-[#DFD0B8]/70 text-sm font-semibold text-[#5D4037] flex items-center justify-center gap-2 cursor-pointer transition-colors"
              >
                <Plus className="w-4 h-4" aria-hidden="true" />
                Thêm cột Kanban
              </button>
            )}
          </div>
        </DndContext>
      </div>

      {/* Modals */}
      <CardDetailModal
        key={selectedTask?.id ?? 'closed'}
        task={selectedTask}
        projectColumns={columns}
        assigneeOptions={assigneeOptions}
        canEdit={canEdit}
        useLiveApi={useLiveApi}
        onTaskUpdated={(updated) => {
          setLiveTasks((prev) => (prev ?? []).map((t) => (t.id === updated.id ? updated : t)))
        }}
        onMoveColumn={(tId, targetColId) => void performOptimisticMove(tId, targetColId)}
        onClose={() => setSelectedTaskId(null)}
      />
      <AiBreakdownModal
        open={aiBreakdownOpen}
        projectId={project.id}
        useLiveApi={useLiveApi}
        columns={columns}
        assigneeOptions={assigneeOptions}
        onTasksCreated={(created) => {
          setLiveTasks((prev) => [...(prev ?? []), ...created])
          setReloadBoardTick((n) => n + 1)
        }}
        onClose={() => setAiBreakdownOpen(false)}
      />
      <WeeklyReportModal
        open={weeklyReportOpen}
        projectId={project.id}
        canRunAi={canRunAi}
        useLiveApi={useLiveApi}
        onClose={() => setWeeklyReportOpen(false)}
      />
      <FlowMetricsModal
        open={metricsOpen}
        projectId={project.id}
        useLiveApi={useLiveApi}
        onClose={() => setMetricsOpen(false)}
      />
      <ImportBoardModal
        open={importOpen}
        projectId={project.id}
        useLiveApi={useLiveApi}
        assigneeOptions={assigneeOptions}
        onImported={() => setReloadBoardTick((n) => n + 1)}
        onClose={() => setImportOpen(false)}
      />
      <CopilotDrawer
        open={copilotOpen}
        projectId={project.id}
        useLiveApi={useLiveApi}
        canEdit={canEdit}
        columns={columns}
        tasks={allProjectTasks}
        assigneeOptions={assigneeOptions}
        onActionConfirmed={() => setReloadBoardTick((n) => n + 1)}
        onClose={() => setCopilotOpen(false)}
      />

      {/* Quick Add Task Modal */}
      <WoodyModal
        open={Boolean(addTaskColId)}
        onClose={() => setAddTaskColId(null)}
        title="Tạo thẻ Task mới"
        maxWidth="max-w-md"
      >
        <form onSubmit={(e) => void handleCreateTask(e)} className="space-y-4">
          <div>
            <label htmlFor="new-task-title" className="block text-xs font-semibold text-[#2C1E16] mb-1">
              Tiêu đề công việc
            </label>
            <input
              id="new-task-title"
              type="text"
              required
              maxLength={255}
              autoFocus
              value={newTaskTitle}
              onChange={(e) => setNewTaskTitle(e.target.value)}
              placeholder="VD: Viết Unit Test cho AuthController"
              className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm"
            />
          </div>
          <div>
            <label htmlFor="new-task-prio" className="block text-xs font-semibold text-[#2C1E16] mb-1">
              Độ ưu tiên
            </label>
            <select
              id="new-task-prio"
              value={newTaskPriority}
              onChange={(e) => setNewTaskPriority(e.target.value as Priority)}
              className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm"
            >
              <option value="LOW">LOW</option>
              <option value="MEDIUM">MEDIUM</option>
              <option value="HIGH">HIGH</option>
              <option value="URGENT">URGENT</option>
            </select>
          </div>
          <div className="flex justify-end gap-2">
            <WoodyButton type="button" variant="secondary" onClick={() => setAddTaskColId(null)}>
              Hủy
            </WoodyButton>
            <WoodyButton type="submit" variant="primary">
              Tạo Task
            </WoodyButton>
          </div>
        </form>
      </WoodyModal>

      {/* Add Column Modal */}
      <WoodyModal
        open={addColOpen}
        onClose={() => setAddColOpen(false)}
        title="Thêm cột Kanban mới"
        maxWidth="max-w-sm"
      >
        <form onSubmit={(e) => void handleCreateColumn(e)} className="space-y-4">
          <div>
            <label htmlFor="new-col-name" className="block text-xs font-semibold text-[#2C1E16] mb-1">
              Tên cột
            </label>
            <input
              id="new-col-name"
              type="text"
              required
              maxLength={80}
              value={newColName}
              onChange={(e) => setNewColName(e.target.value)}
              placeholder="VD: QA Testing"
              className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm"
            />
          </div>
          <div>
            <label htmlFor="new-col-wip" className="block text-xs font-semibold text-[#2C1E16] mb-1">
              WIP Limit (để trống nếu không giới hạn)
            </label>
            <input
              id="new-col-wip"
              type="number"
              min={1}
              value={newColWip}
              onChange={(e) => setNewColWip(e.target.value)}
              placeholder="VD: 4"
              className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm font-mono-code"
            />
          </div>
          <div className="flex justify-end gap-2">
            <WoodyButton type="button" variant="secondary" onClick={() => setAddColOpen(false)}>
              Hủy
            </WoodyButton>
            <WoodyButton type="submit" variant="primary">
              Thêm cột
            </WoodyButton>
          </div>
        </form>
      </WoodyModal>
    </div>
  )
}
