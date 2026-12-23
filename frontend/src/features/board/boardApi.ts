import { api } from '../../lib/api'
import type { ApiResponse, PageResponse } from '../../types/api'
import type {
  KanbanColumn,
  Priority,
  Project,
  Subtask,
  TaskCard,
} from '../../types/kancrew'

export interface TaskDto {
  id: string
  projectId: string
  columnId: string
  storyId?: string | null
  assigneeId?: string | null
  assigneeUsername?: string | null
  assigneeFullName?: string | null
  taskKey: string
  title: string
  description: string
  priority: Priority
  dueDate?: string | null
  estimateHours?: number | null
  position: number
  isBlocked: boolean
  blockedReason?: string | null
  createdByAi: boolean
  movedToColumnAt: string
  completedAt?: string | null
}

export interface CommentDto {
  id: string
  taskId: string
  authorId: string
  authorUsername: string
  authorFullName: string
  content: string
  mentionedUsernames: string[]
  createdAt: string
}

export interface ActivityLogDto {
  id: string
  projectId: string
  taskId?: string | null
  actorUserId?: string | null
  actorUsername: string
  actorType: 'USER' | 'AI' | 'SYSTEM'
  action: string
  details: Record<string, unknown>
  createdAt: string
}

export interface MyTaskItemDto {
  id: string
  projectId: string
  projectName: string
  projectKeyPrefix: string
  columnId: string
  columnName: string
  isDoneColumn: boolean
  taskKey: string
  title: string
  priority: Priority
  dueDate?: string | null
  estimateHours?: number | null
  isBlocked: boolean
  blockedReason?: string | null
  movedToColumnAt: string
  completedAt?: string | null
}

export function mapTaskDtoToCard(dto: TaskDto): TaskCard {
  return {
    id: dto.id,
    projectId: dto.projectId,
    columnId: dto.columnId,
    storyId: dto.storyId ?? null,
    assigneeId: dto.assigneeId ?? null,
    taskKey: dto.taskKey,
    title: dto.title,
    description: dto.description ?? '',
    priority: dto.priority,
    dueDate: dto.dueDate ?? null,
    estimateHours: dto.estimateHours ?? null,
    position: dto.position,
    isBlocked: dto.isBlocked,
    blockedReason: dto.blockedReason ?? null,
    createdByAi: dto.createdByAi,
    movedToColumnAt: dto.movedToColumnAt,
    completedAt: dto.completedAt ?? null,
    subtasks: [],
    comments: [],
  }
}

export async function fetchProjectDetailApi(projectId: string): Promise<Project> {
  const res = await api.get<ApiResponse<Project>>(`/projects/${projectId}`)
  if (!res.data?.data) throw new Error('Project not found')
  return res.data.data
}

export async function fetchColumnsApi(projectId: string): Promise<KanbanColumn[]> {
  const res = await api.get<ApiResponse<KanbanColumn[]>>(`/projects/${projectId}/columns`)
  return res.data?.data ?? []
}

export async function createColumnApi(
  projectId: string,
  payload: { name: string; wipLimit?: number | null; isDoneColumn?: boolean },
): Promise<KanbanColumn> {
  const res = await api.post<ApiResponse<KanbanColumn>>(`/projects/${projectId}/columns`, payload)
  if (!res.data?.data) throw new Error('Failed to create column')
  return res.data.data
}

export async function fetchTasksApi(projectId: string): Promise<TaskCard[]> {
  const res = await api.get<ApiResponse<TaskDto[]>>(`/projects/${projectId}/tasks`)
  return (res.data?.data ?? []).map(mapTaskDtoToCard)
}

export async function createTaskApi(
  projectId: string,
  payload: {
    columnId: string
    title: string
    description?: string
    priority?: Priority
    assigneeId?: string | null
    dueDate?: string | null
    estimateHours?: number | null
  },
): Promise<TaskCard> {
  const res = await api.post<ApiResponse<TaskDto>>(`/projects/${projectId}/tasks`, payload)
  if (!res.data?.data) throw new Error('Failed to create task')
  return mapTaskDtoToCard(res.data.data)
}

export async function updateTaskApi(
  projectId: string,
  taskId: string,
  payload: {
    title?: string
    description?: string
    assigneeId?: string | null
    clearAssignee?: boolean
    priority?: Priority
    dueDate?: string | null
    clearDueDate?: boolean
    estimateHours?: number | null
    isBlocked?: boolean
    blockedReason?: string | null
    clearBlockedReason?: boolean
  },
): Promise<TaskCard> {
  const res = await api.patch<ApiResponse<TaskDto>>(`/projects/${projectId}/tasks/${taskId}`, payload)
  if (!res.data?.data) throw new Error('Failed to update task')
  return mapTaskDtoToCard(res.data.data)
}

export async function moveTaskApi(
  projectId: string,
  taskId: string,
  targetColumnId: string,
  targetPosition?: number,
): Promise<TaskCard> {
  const res = await api.patch<ApiResponse<TaskDto>>(
    `/projects/${projectId}/tasks/${taskId}/move`,
    { targetColumnId, targetPosition },
  )
  if (!res.data?.data) throw new Error('Failed to move task')
  return mapTaskDtoToCard(res.data.data)
}

export async function fetchSubtasksApi(projectId: string, taskId: string): Promise<Subtask[]> {
  const res = await api.get<ApiResponse<Subtask[]>>(`/projects/${projectId}/tasks/${taskId}/subtasks`)
  return res.data?.data ?? []
}

export async function createSubtaskApi(
  projectId: string,
  taskId: string,
  title: string,
): Promise<Subtask> {
  const res = await api.post<ApiResponse<Subtask>>(
    `/projects/${projectId}/tasks/${taskId}/subtasks`,
    { title },
  )
  if (!res.data?.data) throw new Error('Failed to create subtask')
  return res.data.data
}

export async function updateSubtaskApi(
  projectId: string,
  taskId: string,
  subtaskId: string,
  payload: { title?: string; isCompleted?: boolean },
): Promise<Subtask> {
  const res = await api.patch<ApiResponse<Subtask>>(
    `/projects/${projectId}/tasks/${taskId}/subtasks/${subtaskId}`,
    payload,
  )
  if (!res.data?.data) throw new Error('Failed to update subtask')
  return res.data.data
}

export async function fetchCommentsApi(projectId: string, taskId: string): Promise<CommentDto[]> {
  const res = await api.get<ApiResponse<CommentDto[]>>(`/projects/${projectId}/tasks/${taskId}/comments`)
  return res.data?.data ?? []
}

export async function addCommentApi(
  projectId: string,
  taskId: string,
  content: string,
): Promise<CommentDto> {
  const res = await api.post<ApiResponse<CommentDto>>(
    `/projects/${projectId}/tasks/${taskId}/comments`,
    { content },
  )
  if (!res.data?.data) throw new Error('Failed to post comment')
  return res.data.data
}

export async function fetchTaskActivitiesApi(
  projectId: string,
  taskId: string,
): Promise<ActivityLogDto[]> {
  const res = await api.get<ApiResponse<ActivityLogDto[]>>(
    `/projects/${projectId}/tasks/${taskId}/activities`,
  )
  return res.data?.data ?? []
}

export async function fetchMyTasksApi(params: {
  filter?: 'ALL' | 'OVERDUE' | 'BLOCKED' | 'URGENT_HIGH'
  q?: string
  page?: number
  size?: number
}): Promise<PageResponse<MyTaskItemDto>> {
  const res = await api.get<ApiResponse<PageResponse<MyTaskItemDto>>>('/my-tasks', { params })
  if (!res.data?.data) {
    return {
      content: [],
      page: 0,
      size: 20,
      totalElements: 0,
      totalPages: 0,
      first: true,
      last: true,
      hasNext: false,
      hasPrevious: false,
    }
  }
  return res.data.data
}
