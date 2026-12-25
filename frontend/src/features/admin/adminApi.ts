import { api } from '../../lib/api'
import type { ApiResponse, PageResponse } from '../../types/api'
import type {
  AiFeature,
  AiUsageStatus,
  GlobalRole,
  ProjectStatus,
  UserStatus,
} from '../../types/kancrew'

export type AdminAiFeature = AiFeature | 'BOARD_COPILOT'

export interface AdminOverviewDto {
  totalUsers: number
  activeUsers: number
  suspendedUsers: number
  dau: number
  mau: number
  totalProjects: number
  activeProjects: number
  archivedProjects: number
  totalTasks: number
  aiKillSwitchEnabled: boolean
  aiKillSwitchReason: string
  aiTokensLast30Days: number
  aiEstimatedCostUsdLast30Days: number
  aiRequestsLast30Days: number
  aiErrorOrFallbackCountLast30Days: number
}

export interface AdminAiKillSwitchDto {
  enabled: boolean
  reason: string
  updatedAt: string | null
  updatedBy: string | null
}

export interface AdminAiUsageLogDto {
  id: string
  projectId: string | null
  projectName: string
  userId: string | null
  username: string
  feature: AdminAiFeature
  model: string
  promptTokens: number
  completionTokens: number
  estimatedCostUsd: number
  latencyMs: number
  status: AiUsageStatus
  errorCode: string | null
  createdAt: string
}

export interface AdminDailyAiStatDto {
  date: string
  requests: number
  tokens: number
  costUsd: number
  errorCount: number
}

export interface AdminProjectAiStatDto {
  projectId: string
  projectName: string
  requests: number
  tokens: number
  costUsd: number
  errorCount: number
}

export interface AdminAiSummaryDto {
  totalRequests: number
  totalTokens: number
  totalEstimatedCostUsd: number
  failureOrFallbackCount: number
  errorRatePercent: number
  dailyStats: AdminDailyAiStatDto[]
  topProjects: AdminProjectAiStatDto[]
}

export interface AdminUserDto {
  id: string
  username: string
  email: string
  fullName: string
  avatarUrl: string | null
  systemRole: GlobalRole
  status: UserStatus
  emailVerified: boolean
  lockedUntil: string | null
  createdAt: string
  updatedAt: string
}

export interface AdminProjectMetadataDto {
  id: string
  keyPrefix: string
  name: string
  ownerId: string
  ownerUsername: string
  status: ProjectStatus
  aiEnabled: boolean
  allowMemberAi: boolean
  aiMonthlyQuota: number
  aiTokensUsedThisMonth: number
  memberCount: number
  taskCount: number
  createdAt: string
  updatedAt: string
}

export interface AdminAuditLogDto {
  id: string
  actorUserId: string | null
  actorUsername: string
  action: string
  targetType: string
  targetId: string | null
  metadata: Record<string, unknown> | null
  ipAddress: string | null
  createdAt: string
}

export function emptyPage<T>(size = 20): PageResponse<T> {
  return {
    content: [],
    page: 0,
    size,
    totalElements: 0,
    totalPages: 0,
    first: true,
    last: true,
    hasNext: false,
    hasPrevious: false,
  }
}

export async function fetchAdminOverviewApi(): Promise<AdminOverviewDto> {
  const res = await api.get<ApiResponse<AdminOverviewDto>>('/admin/overview')
  if (!res.data?.data) throw new Error('Empty response loading admin overview')
  return res.data.data
}

export async function updateAdminKillSwitchApi(
  enabled: boolean,
  reason?: string,
): Promise<AdminAiKillSwitchDto> {
  const res = await api.patch<ApiResponse<AdminAiKillSwitchDto>>('/admin/ai/kill-switch', {
    enabled,
    reason: reason?.trim() || '',
  })
  if (!res.data?.data) throw new Error('Empty response updating kill switch')
  return res.data.data
}

export async function fetchAdminAiSummaryApi(params?: {
  from?: string
  to?: string
}): Promise<AdminAiSummaryDto> {
  const res = await api.get<ApiResponse<AdminAiSummaryDto>>('/admin/ai/summary', { params })
  if (!res.data?.data) throw new Error('Empty response loading AI summary')
  return res.data.data
}

export async function fetchAdminAiLogsApi(params?: {
  projectId?: string
  status?: AiUsageStatus
  feature?: AdminAiFeature
  from?: string
  to?: string
  page?: number
  size?: number
}): Promise<PageResponse<AdminAiUsageLogDto>> {
  const res = await api.get<ApiResponse<PageResponse<AdminAiUsageLogDto>>>('/admin/ai/logs', {
    params,
  })
  return res.data?.data ?? emptyPage<AdminAiUsageLogDto>()
}

export async function fetchAdminUsersApi(params?: {
  q?: string
  status?: UserStatus
  systemRole?: GlobalRole
  page?: number
  size?: number
}): Promise<PageResponse<AdminUserDto>> {
  const res = await api.get<ApiResponse<PageResponse<AdminUserDto>>>('/admin/users', { params })
  return res.data?.data ?? emptyPage<AdminUserDto>()
}

export async function updateAdminUserStatusApi(
  userId: string,
  status: UserStatus,
  reason?: string,
): Promise<AdminUserDto> {
  const res = await api.patch<ApiResponse<AdminUserDto>>(`/admin/users/${userId}/status`, {
    status,
    reason: reason?.trim() || undefined,
  })
  if (!res.data?.data) throw new Error('Empty response updating user status')
  return res.data.data
}

export async function updateAdminUserRoleApi(
  userId: string,
  systemRole: GlobalRole,
): Promise<AdminUserDto> {
  const res = await api.patch<ApiResponse<AdminUserDto>>(`/admin/users/${userId}/role`, {
    systemRole,
  })
  if (!res.data?.data) throw new Error('Empty response updating user role')
  return res.data.data
}

export async function fetchAdminProjectsApi(params?: {
  q?: string
  status?: ProjectStatus
  page?: number
  size?: number
}): Promise<PageResponse<AdminProjectMetadataDto>> {
  const res = await api.get<ApiResponse<PageResponse<AdminProjectMetadataDto>>>('/admin/projects', {
    params,
  })
  return res.data?.data ?? emptyPage<AdminProjectMetadataDto>()
}

export async function updateAdminProjectAiConfigApi(
  projectId: string,
  payload: {
    aiEnabled?: boolean
    allowMemberAi?: boolean
    aiMonthlyQuota?: number
  },
): Promise<AdminProjectMetadataDto> {
  const res = await api.patch<ApiResponse<AdminProjectMetadataDto>>(
    `/admin/projects/${projectId}/ai-config`,
    payload,
  )
  if (!res.data?.data) throw new Error('Empty response updating project AI config')
  return res.data.data
}

export async function archiveAdminProjectApi(projectId: string): Promise<AdminProjectMetadataDto> {
  const res = await api.post<ApiResponse<AdminProjectMetadataDto>>(
    `/admin/projects/${projectId}/archive`,
  )
  if (!res.data?.data) throw new Error('Empty response archiving project')
  return res.data.data
}

export async function restoreAdminProjectApi(projectId: string): Promise<AdminProjectMetadataDto> {
  const res = await api.post<ApiResponse<AdminProjectMetadataDto>>(
    `/admin/projects/${projectId}/restore`,
  )
  if (!res.data?.data) throw new Error('Empty response restoring project')
  return res.data.data
}

export async function fetchAdminAuditLogsApi(params?: {
  action?: string
  actorUserId?: string
  from?: string
  to?: string
  page?: number
  size?: number
}): Promise<PageResponse<AdminAuditLogDto>> {
  const res = await api.get<ApiResponse<PageResponse<AdminAuditLogDto>>>('/admin/audit-logs', {
    params,
  })
  return res.data?.data ?? emptyPage<AdminAuditLogDto>()
}
