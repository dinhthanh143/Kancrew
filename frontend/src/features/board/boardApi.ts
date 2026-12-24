import { api } from '../../lib/api'
import type { ApiResponse, PageResponse } from '../../types/api'
import type {
  AiWeeklyReport,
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

export interface FlowMetricsSummaryDto {
  totalTasks: number
  completedTasks: number
  activeWipTasks: number
  blockedTasks: number
  overdueTasks: number
  avgCycleTimeDays: number
  avgWipAgeDays: number
  bottleneckColumnName?: string | null
}

export interface WeeklyThroughputDto {
  weekStart: string
  week: string
  completed: number
  created: number
}

export interface ColumnCycleTimeDto {
  columnId: string
  columnName: string
  position: number
  wipLimit?: number | null
  doneColumn: boolean
  taskCount: number
  avgDays: number
  maxDays: number
}

export interface WipAgingBucketDto {
  bucket: '0-3d' | '4-7d' | '>7d' | string
  label: string
  count: number
  percentage: number
}

export interface AgingWipTaskDto {
  taskId: string
  taskKey: string
  title: string
  columnId: string
  columnName: string
  assigneeUsername?: string | null
  priority: Priority
  blocked: boolean
  ageDays: number
}

export interface FlowMetricsResponseDto {
  projectId: string
  fromDate: string
  toDate: string
  summary: FlowMetricsSummaryDto
  weeklyThroughput: WeeklyThroughputDto[]
  columnCycleTimes: ColumnCycleTimeDto[]
  wipAging: WipAgingBucketDto[]
  oldestWipTasks: AgingWipTaskDto[]
}

export type ImportSourceType = 'TRELLO_JSON' | 'CSV' | 'XLSX'

export interface ImportColumnMappingDto {
  titleColumn?: string | null
  columnColumn?: string | null
  descriptionColumn?: string | null
  priorityColumn?: string | null
  dueDateColumn?: string | null
  estimateHoursColumn?: string | null
  assigneeColumn?: string | null
}

export interface ImportSubtaskDto {
  title: string
  completed: boolean
}

export interface ImportPreviewColumnDto {
  name: string
  existsInProject: boolean
  doneColumn: boolean
  taskCount: number
}

export interface ImportPreviewRowDto {
  rowNumber: number
  title: string
  columnName: string
  description?: string | null
  priority: Priority
  dueDate?: string | null
  estimateHours?: number | null
  assigneeUsername?: string | null
  subtasks: ImportSubtaskDto[]
  valid: boolean
  formulaSanitized: boolean
  warnings: string[]
}

export interface ImportPreviewResponseDto {
  projectId: string
  sourceType: ImportSourceType
  fileName: string
  fileSizeBytes: number
  detectedHeaders: string[]
  appliedMapping?: ImportColumnMappingDto | null
  totalRows: number
  validRows: number
  warningRows: number
  invalidRows: number
  skippedArchivedCount: number
  columns: ImportPreviewColumnDto[]
  rows: ImportPreviewRowDto[]
}

export interface ImportCommitColumnInput {
  name: string
  wipLimit?: number | null
  isDoneColumn?: boolean
}

export interface ImportCommitTaskInput {
  title: string
  columnName: string
  description?: string | null
  priority: Priority
  dueDate?: string | null
  estimateHours?: number | null
  assigneeUsername?: string | null
  subtasks: ImportSubtaskDto[]
}

export interface ImportCommitRequestDto {
  sourceType?: ImportSourceType
  columns: ImportCommitColumnInput[]
  tasks: ImportCommitTaskInput[]
}

export interface ImportCommitResponseDto {
  projectId: string
  sourceType: ImportSourceType
  columnsCreated: number
  tasksCreated: number
  subtasksCreated: number
  createdTaskKeys: string[]
}

export async function fetchFlowMetricsApi(
  projectId: string,
  params?: { from?: string; to?: string; weeks?: number },
): Promise<FlowMetricsResponseDto> {
  const res = await api.get<ApiResponse<FlowMetricsResponseDto>>(`/projects/${projectId}/metrics`, {
    params,
  })
  if (!res.data?.data) throw new Error('Failed to load flow metrics')
  return res.data.data
}

export async function previewBoardImportApi(
  projectId: string,
  file: File,
  options?: {
    sourceType?: ImportSourceType
    mapping?: ImportColumnMappingDto
    onUploadProgress?: (percent: number) => void
  },
): Promise<ImportPreviewResponseDto> {
  const formData = new FormData()
  formData.append('file', file)
  if (options?.sourceType) {
    formData.append('sourceType', options.sourceType)
  }
  if (options?.mapping) {
    formData.append('mappingJson', JSON.stringify(options.mapping))
  }

  const res = await api.post<ApiResponse<ImportPreviewResponseDto>>(
    `/projects/${projectId}/import/preview`,
    formData,
    {
      headers: { 'Content-Type': 'multipart/form-data' },
      onUploadProgress: (evt) => {
        if (!options?.onUploadProgress || !evt.total) return
        const pct = Math.min(95, Math.round((evt.loaded / evt.total) * 100))
        options.onUploadProgress(pct)
      },
    },
  )
  if (!res.data?.data) throw new Error('Failed to preview import file')
  return res.data.data
}

export async function commitBoardImportApi(
  projectId: string,
  payload: ImportCommitRequestDto,
): Promise<ImportCommitResponseDto> {
  const res = await api.post<ApiResponse<ImportCommitResponseDto>>(
    `/projects/${projectId}/import/commit`,
    payload,
  )
  if (!res.data?.data) throw new Error('Failed to commit board import')
  return res.data.data
}

export interface UserStoryDto {
  id: string
  projectId: string
  title: string
  description?: string | null
  acceptanceCriteria?: string | null
  priority: Priority
  createdBy: string
  createdAt: string
}

export interface StoryBreakdownDraftDto {
  tempId: string
  title: string
  description: string
  priority: Priority
  estimateHours: number
  columnId: string | null
  assigneeId?: string | null
  suggestedAssigneeUsername?: string | null
}

export interface StoryBreakdownPreviewResponseDto {
  projectId: string
  storyId?: string | null
  storyTitle: string
  model: string
  usedFallback: boolean
  retried: boolean
  fallbackReason?: string | null
  allowManualEntry: boolean
  drafts: StoryBreakdownDraftDto[]
}

export interface StoryBreakdownConfirmItemDto {
  title: string
  description?: string | null
  priority: Priority
  estimateHours?: number | null
  columnId: string
  assigneeId?: string | null
}

export async function fetchProjectStoriesApi(projectId: string): Promise<UserStoryDto[]> {
  const res = await api.get<ApiResponse<UserStoryDto[]>>(`/projects/${projectId}/stories`)
  return res.data?.data ?? []
}

export async function createProjectStoryApi(
  projectId: string,
  payload: {
    title: string
    description?: string | null
    acceptanceCriteria?: string | null
    priority?: Priority
  },
): Promise<UserStoryDto> {
  const res = await api.post<ApiResponse<UserStoryDto>>(`/projects/${projectId}/stories`, payload)
  if (!res.data?.data) throw new Error('Failed to create user story')
  return res.data.data
}

export async function previewStoryBreakdownApi(
  projectId: string,
  payload: {
    storyId?: string | null
    customTitle?: string | null
    customDescription?: string | null
    customContext?: string | null
  },
): Promise<StoryBreakdownPreviewResponseDto> {
  const res = await api.post<ApiResponse<StoryBreakdownPreviewResponseDto>>(
    `/projects/${projectId}/ai/breakdown/preview`,
    payload,
  )
  if (!res.data?.data) throw new Error('Failed to generate AI breakdown preview')
  return res.data.data
}

export async function confirmStoryBreakdownApi(
  projectId: string,
  payload: {
    storyId?: string | null
    tasks: StoryBreakdownConfirmItemDto[]
  },
): Promise<TaskCard[]> {
  const res = await api.post<ApiResponse<TaskDto[]>>(
    `/projects/${projectId}/ai/breakdown/confirm`,
    payload,
  )
  return (res.data?.data ?? []).map(mapTaskDtoToCard)
}

export interface WeeklyReportApiDto extends AiWeeklyReport {
  usedFallback: boolean
  fallbackReason?: string | null
  cooldownRemainingSeconds: number
}

export async function fetchWeeklyReportsApi(projectId: string): Promise<WeeklyReportApiDto[]> {
  const res = await api.get<ApiResponse<WeeklyReportApiDto[]>>(
    `/projects/${projectId}/ai/weekly-reports`,
  )
  return res.data?.data ?? []
}

export async function generateWeeklyReportApi(projectId: string): Promise<WeeklyReportApiDto> {
  const res = await api.post<ApiResponse<WeeklyReportApiDto>>(
    `/projects/${projectId}/ai/weekly-reports/generate`,
  )
  if (!res.data?.data) throw new Error('Failed to generate weekly report')
  return res.data.data
}

export type CopilotActionType =
  | 'CREATE_TASK'
  | 'MOVE_TASK'
  | 'ASSIGN_TASK'
  | 'FLAG_BLOCKED'
  | 'QUERY_SUMMARY'

export interface CopilotProposalDto {
  projectId: string
  actionType: CopilotActionType
  summary: string
  requiresConfirmation: boolean
  allowedForCurrentUser: boolean
  usedFallback: boolean
  fallbackReason?: string | null
  taskId?: string | null
  taskKey?: string | null
  title?: string | null
  description?: string | null
  priority: Priority
  targetColumnId?: string | null
  targetColumnName?: string | null
  assigneeId?: string | null
  assigneeUsername?: string | null
  blockedReason?: string | null
}

export interface CopilotConfirmPayloadDto {
  actionType: CopilotActionType
  taskId?: string | null
  title?: string | null
  description?: string | null
  priority?: Priority
  targetColumnId?: string | null
  assigneeId?: string | null
  blockedReason?: string | null
}

export interface CopilotConfirmResponseDto {
  projectId: string
  actionType: CopilotActionType
  message: string
  affectedTask?: TaskDto | null
}

export async function proposeCopilotActionApi(
  projectId: string,
  message: string,
): Promise<CopilotProposalDto> {
  const res = await api.post<ApiResponse<CopilotProposalDto>>(
    `/projects/${projectId}/ai/copilot/propose`,
    { message },
  )
  if (!res.data?.data) throw new Error('Failed to propose copilot action')
  return res.data.data
}

export async function confirmCopilotActionApi(
  projectId: string,
  payload: CopilotConfirmPayloadDto,
): Promise<CopilotConfirmResponseDto> {
  const res = await api.post<ApiResponse<CopilotConfirmResponseDto>>(
    `/projects/${projectId}/ai/copilot/confirm`,
    payload,
  )
  if (!res.data?.data) throw new Error('Failed to execute copilot action')
  return res.data.data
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
