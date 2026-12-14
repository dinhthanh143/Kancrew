import React, { useMemo, useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router-dom'
import {
  DndContext,
  PointerSensor,
  closestCorners,
  useDroppable,
  useSensor,
  useSensors,
  type DragEndEvent,
} from '@dnd-kit/core'
import { SortableContext, verticalListSortingStrategy } from '@dnd-kit/sortable'
import {
  AlertTriangle,
  BarChart3,
  CheckCircle2,
  FileSpreadsheet,
  Lock,
  Plus,
  Search,
  Settings,
  Sparkles,
  Upload,
} from 'lucide-react'
import { useDispatch, useSelector } from 'react-redux'
import type { RootState } from '../../store'
import { addColumn, addTask, moveTask } from '../../store/kancrewSlice'
import type { KanbanColumn, Priority, TaskCard } from '../../types/kancrew'
import { RoleBadge, WoodyButton, WoodyModal } from '../../components/ui/WoodyPrimitives'
import { TaskCardItem } from './TaskCardItem'
import { CardDetailModal } from './CardDetailModal'
import { AiBreakdownModal } from './AiBreakdownModal'
import { WeeklyReportModal } from './WeeklyReportModal'
import { FlowMetricsModal } from './FlowMetricsModal'
import { ImportBoardModal } from './ImportBoardModal'

function DroppableColumn({
  column,
  tasks,
  users,
  canEdit,
  onSelectTask,
  onQuickAddTask,
}: {
  column: KanbanColumn
  tasks: TaskCard[]
  users: RootState['kancrew']['users']
  canEdit: boolean
  onSelectTask: (task: TaskCard) => void
  onQuickAddTask: (columnId: string) => void
}) {
  const { setNodeRef, isOver } = useDroppable({ id: column.id })
  const count = tasks.length
  const isAtWip = column.wipLimit !== null && count === column.wipLimit
  const isOverWip = column.wipLimit !== null && count > column.wipLimit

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
              assignee={users.find((u) => u.id === task.assigneeId)}
              isDoneColumn={column.isDoneColumn}
              disabledDrag={!canEdit}
              onClick={() => onSelectTask(task)}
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
  const [searchParams] = useSearchParams()
  const dispatch = useDispatch()

  const user = useSelector((s: RootState) => s.auth.user)
  const users = useSelector((s: RootState) => s.kancrew.users)
  const projects = useSelector((s: RootState) => s.kancrew.projects)
  const members = useSelector((s: RootState) => s.kancrew.members)
  const allColumns = useSelector((s: RootState) => s.kancrew.columns)
  const allTasks = useSelector((s: RootState) => s.kancrew.tasks)

  const project = projects.find((p) => p.id === projectId) ?? projects[0]
  const columns = useMemo(
    () =>
      allColumns
        .filter((c) => c.projectId === project?.id)
        .sort((a, b) => a.position - b.position),
    [allColumns, project?.id],
  )

  // Determine effective project role from members list (supports Demo Role Switcher!)
  const memberRecord = members.find(
    (m) => m.projectId === project?.id && m.userId === user?.id,
  )
  const effectiveRole = memberRecord?.role ?? project?.myRole ?? 'VIEWER'
  const canEdit = effectiveRole === 'OWNER' || effectiveRole === 'MEMBER'
  const canRunAi =
    effectiveRole === 'OWNER' || (effectiveRole === 'MEMBER' && Boolean(project?.allowMemberAi))

  // Filters
  const [searchText, setSearchText] = useState('')
  const [filterUsername, setFilterUsername] = useState('')
  const [filterPriority, setFilterPriority] = useState<string>('')
  const [onlyBlocked, setOnlyBlocked] = useState(false)

  // Modals
  const [selectedTaskId, setSelectedTaskId] = useState<string | null>(null)
  const [aiBreakdownOpen, setAiBreakdownOpen] = useState(false)
  const [weeklyReportOpen, setWeeklyReportOpen] = useState(false)
  const [metricsOpen, setMetricsOpen] = useState(false)
  const [importOpen, setImportOpen] = useState(searchParams.get('openImport') === '1')
  const [addTaskColId, setAddTaskColId] = useState<string | null>(null)
  const [newTaskTitle, setNewTaskTitle] = useState('')
  const [newTaskPriority, setNewTaskPriority] = useState<Priority>('MEDIUM')
  const [addColOpen, setAddColOpen] = useState(false)
  const [newColName, setNewColName] = useState('')
  const [newColWip, setNewColWip] = useState('')

  const sensors = useSensors(useSensor(PointerSensor, { activationConstraint: { distance: 5 } }))

  const filteredTasks = useMemo(() => {
    return allTasks
      .filter((t) => t.projectId === project?.id)
      .filter((t) => {
        if (searchText.trim()) {
          const q = searchText.toLowerCase()
          if (!t.title.toLowerCase().includes(q) && !t.taskKey.toLowerCase().includes(q)) {
            return false
          }
        }
        if (filterUsername) {
          const assignee = users.find((u) => u.id === t.assigneeId)
          if (assignee?.username !== filterUsername) return false
        }
        if (filterPriority && t.priority !== filterPriority) return false
        if (onlyBlocked && !t.isBlocked) return false
        return true
      })
  }, [allTasks, project?.id, searchText, filterUsername, filterPriority, onlyBlocked, users])

  const selectedTask = allTasks.find((t) => t.id === selectedTaskId) ?? null

  const handleDragEnd = (event: DragEndEvent) => {
    if (!canEdit) return
    const { active, over } = event
    if (!over) return
    const activeId = String(active.id)
    const overId = String(over.id)

    const isOverColumn = columns.some((c) => c.id === overId)
    if (isOverColumn) {
      dispatch(moveTask({ taskId: activeId, targetColumnId: overId }))
      return
    }

    const overTask = allTasks.find((t) => t.id === overId)
    if (overTask) {
      dispatch(moveTask({ taskId: activeId, targetColumnId: overTask.columnId }))
    }
  }

  const handleCreateTask = (e: React.FormEvent) => {
    e.preventDefault()
    if (!newTaskTitle.trim() || !addTaskColId || !project) return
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
  }

  const handleCreateColumn = (e: React.FormEvent) => {
    e.preventDefault()
    if (!newColName.trim() || !project) return
    dispatch(
      addColumn({
        projectId: project.id,
        name: newColName.trim(),
        wipLimit: newColWip ? Number(newColWip) : null,
      }),
    )
    setNewColName('')
    setNewColWip('')
    setAddColOpen(false)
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
          <WoodyButton size="sm" variant="secondary" onClick={() => setMetricsOpen(true)}>
            <BarChart3 className="w-3.5 h-3.5" aria-hidden="true" />
            Flow Metrics
          </WoodyButton>
          {canEdit && (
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

      {/* Search & Filter Bar */}
      <div className="px-5 py-2.5 bg-[#DFD0B8]/45 border-b border-[#CBB697] flex flex-wrap items-center gap-2.5">
        <div className="relative flex-1 min-w-[200px] max-w-xs">
          <Search className="w-3.5 h-3.5 text-[#6B5848] absolute left-3 top-1/2 -translate-y-1/2" aria-hidden="true" />
          <input
            type="text"
            value={searchText}
            onChange={(e) => setSearchText(e.target.value)}
            placeholder="Tìm theo mã KC-01 hoặc tiêu đề..."
            className="w-full pl-8 pr-3 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs focus:outline-none focus:border-[#D97706]"
          />
        </div>

        <select
          aria-label="Lọc theo thành viên"
          value={filterUsername}
          onChange={(e) => setFilterUsername(e.target.value)}
          className="px-2.5 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs"
        >
          <option value="">Tất cả @username</option>
          {users
            .filter((u) => u.systemRole !== 'SYSTEM_ADMIN')
            .map((u) => (
              <option key={u.id} value={u.username}>
                @{u.username}
              </option>
            ))}
        </select>

        <select
          aria-label="Lọc theo độ ưu tiên"
          value={filterPriority}
          onChange={(e) => setFilterPriority(e.target.value)}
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
            onChange={(e) => setOnlyBlocked(e.target.checked)}
            className="accent-[#B91C1C]"
          />
          Chỉ xem Blocked
        </label>
      </div>

      {/* Horizontal Kanban Canvas */}
      <div className="flex-1 overflow-x-auto overflow-y-hidden p-5 wood-scroll">
        <DndContext sensors={sensors} collisionDetection={closestCorners} onDragEnd={handleDragEnd}>
          <div className="flex items-start gap-4 h-full">
            {columns.map((col) => {
              const colTasks = filteredTasks
                .filter((t) => t.columnId === col.id)
                .sort((a, b) => a.position - b.position)
              return (
                <DroppableColumn
                  key={col.id}
                  column={col}
                  tasks={colTasks}
                  users={users}
                  canEdit={canEdit}
                  onSelectTask={(t) => setSelectedTaskId(t.id)}
                  onQuickAddTask={(colId) => setAddTaskColId(colId)}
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
        task={selectedTask}
        canEdit={canEdit}
        onClose={() => setSelectedTaskId(null)}
      />
      <AiBreakdownModal
        open={aiBreakdownOpen}
        projectId={project.id}
        onClose={() => setAiBreakdownOpen(false)}
      />
      <WeeklyReportModal
        open={weeklyReportOpen}
        projectId={project.id}
        canRunAi={canRunAi}
        onClose={() => setWeeklyReportOpen(false)}
      />
      <FlowMetricsModal open={metricsOpen} onClose={() => setMetricsOpen(false)} />
      <ImportBoardModal
        open={importOpen}
        projectId={project.id}
        onClose={() => setImportOpen(false)}
      />

      {/* Quick Add Task Modal */}
      <WoodyModal
        open={Boolean(addTaskColId)}
        onClose={() => setAddTaskColId(null)}
        title="Tạo thẻ Task mới"
        maxWidth="max-w-md"
      >
        <form onSubmit={handleCreateTask} className="space-y-4">
          <div>
            <label htmlFor="new-task-title" className="block text-xs font-semibold text-[#2C1E16] mb-1">
              Tiêu đề công việc
            </label>
            <input
              id="new-task-title"
              type="text"
              required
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
        <form onSubmit={handleCreateColumn} className="space-y-4">
          <div>
            <label htmlFor="new-col-name" className="block text-xs font-semibold text-[#2C1E16] mb-1">
              Tên cột
            </label>
            <input
              id="new-col-name"
              type="text"
              required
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
