import type { KanbanColumn, TaskCard } from '../../types/kancrew'

export function validateBlockedReason(isBlocked: boolean, reason: string | null | undefined): string | null {
  if (!isBlocked) return null
  const trimmed = (reason ?? '').trim()
  if (trimmed.length < 5) {
    return 'Lý do Blocked phải có ít nhất 5 ký tự.'
  }
  return null
}

/**
 * Computes optimistic state for moving a card across or within columns,
 * keeping movedToColumnAt intact for same-column reorders and updating completedAt
 * when entering or leaving a Done column.
 */
export function applyOptimisticTaskMove(
  tasks: TaskCard[],
  columns: KanbanColumn[],
  taskId: string,
  targetColumnId: string,
  targetPosition?: number,
  nowIso: string = new Date().toISOString(),
): TaskCard[] {
  const moving = tasks.find((t) => t.id === taskId)
  if (!moving) return tasks

  const targetCol = columns.find((c) => c.id === targetColumnId)
  const changedColumn = moving.columnId !== targetColumnId

  const destSiblings = tasks
    .filter((t) => t.columnId === targetColumnId && t.id !== taskId)
    .sort((a, b) => a.position - b.position)

  const insertIdx =
    targetPosition === undefined
      ? destSiblings.length
      : Math.max(0, Math.min(targetPosition, destSiblings.length))

  const updatedMoving: TaskCard = {
    ...moving,
    columnId: targetColumnId,
    movedToColumnAt: changedColumn ? nowIso : moving.movedToColumnAt,
    completedAt: changedColumn
      ? targetCol?.isDoneColumn
        ? nowIso
        : null
      : moving.completedAt,
  }

  destSiblings.splice(insertIdx, 0, updatedMoving)
  const destPositionById = new Map<string, number>()
  destSiblings.forEach((t, idx) => destPositionById.set(t.id, idx))

  const sourcePositionById = new Map<string, number>()
  if (changedColumn) {
    tasks
      .filter((t) => t.columnId === moving.columnId && t.id !== taskId)
      .sort((a, b) => a.position - b.position)
      .forEach((t, idx) => sourcePositionById.set(t.id, idx))
  }

  return tasks.map((t) => {
    if (t.id === taskId) {
      return { ...updatedMoving, position: destPositionById.get(t.id) ?? 0 }
    }
    if (destPositionById.has(t.id)) {
      return { ...t, position: destPositionById.get(t.id)! }
    }
    if (sourcePositionById.has(t.id)) {
      return { ...t, position: sourcePositionById.get(t.id)! }
    }
    return t
  })
}
