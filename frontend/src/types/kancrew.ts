export type GlobalRole = 'SYSTEM_ADMIN' | 'STANDARD_USER'
export type ProjectRole = 'OWNER' | 'MEMBER' | 'VIEWER'
export type UserStatus = 'ACTIVE' | 'SUSPENDED'
export type ProjectStatus = 'ACTIVE' | 'ARCHIVED'
export type Priority = 'LOW' | 'MEDIUM' | 'HIGH' | 'URGENT'
export type InvitationStatus = 'PENDING' | 'ACCEPTED' | 'EXPIRED' | 'REVOKED'
export type WebhookProvider = 'ZALO_BOT' | 'ZALO_OA' | 'N8N' | 'GENERIC'
export type WebhookEvent = 'TASK_BLOCKED' | 'TASK_OVERDUE' | 'WEEKLY_REPORT_READY'
export type AiFeature = 'STORY_BREAKDOWN' | 'WEEKLY_REPORT'
export type AiUsageStatus = 'SUCCESS' | 'RETRY_SUCCESS' | 'FAILED' | 'FALLBACK'

export interface User {
  id: string
  username: string
  email: string
  fullName: string
  avatarUrl?: string | null
  systemRole: GlobalRole
  status: UserStatus
  createdAt: string
}

export interface UserContact {
  id: string
  ownerUserId: string
  contactUserId?: string | null
  aliasName: string
  email: string
  username?: string | null
  defaultRole: ProjectRole
  groupName?: string | null
}

export interface Project {
  id: string
  keyPrefix: string
  name: string
  description: string
  ownerId: string
  aiEnabled: boolean
  allowMemberAi: boolean
  aiMonthlyQuota: number
  aiTokensUsedThisMonth: number
  emailNotify: boolean
  status: 'ACTIVE' | 'ARCHIVED'
  myRole: ProjectRole
  memberCount: number
  taskCount: number
  overdueCount: number
  blockedCount: number
  createdAt: string
}

export interface ProjectMember {
  id: string
  projectId: string
  userId: string
  username: string
  fullName: string
  email: string
  role: ProjectRole
  joinedAt: string
}

export interface ProjectInvitation {
  id: string
  projectId: string
  projectName: string
  invitedByUsername: string
  targetEmail: string
  targetUsername?: string | null
  role: ProjectRole
  token: string
  status: InvitationStatus
  expiresAt: string
}

export interface ProjectWebhook {
  id: string
  projectId: string
  name: string
  provider: WebhookProvider
  webhookUrl: string
  events: WebhookEvent[]
  isActive: boolean
}

export interface KanbanColumn {
  id: string
  projectId: string
  name: string
  position: number
  wipLimit: number | null
  isDoneColumn: boolean
}

export interface Subtask {
  id: string
  taskId: string
  title: string
  isCompleted: boolean
  position: number
}

export interface TaskComment {
  id: string
  taskId: string
  userId: string
  username: string
  fullName: string
  content: string
  createdAt: string
}

export interface ActivityLog {
  id: string
  projectId: string
  taskId?: string | null
  actorUsername: string
  actorType: 'USER' | 'AI' | 'SYSTEM'
  action: string
  detail: string
  createdAt: string
}

export interface UserStory {
  id: string
  projectId: string
  title: string
  description: string
  acceptanceCriteria: string
  priority: Priority
}

export interface TaskCard {
  id: string
  projectId: string
  columnId: string
  storyId?: string | null
  assigneeId?: string | null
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
  subtasks: Subtask[]
  comments: TaskComment[]
}

export interface AiBreakdownDraftTask {
  tempId: string
  selected: boolean
  title: string
  description: string
  priority: Priority
  estimateHours: number
  assigneeId?: string | null
  columnId: string
}

export interface AiWeeklyReport {
  id: string
  projectId: string
  periodStart: string
  periodEnd: string
  triggerType: 'SCHEDULED' | 'ON_DEMAND'
  triggeredByUsername: string
  createdAt: string
  deterministicMetrics: {
    totalTasks: number
    completedThisWeek: number
    onTimeRate: number
    overdueCount: number
    blockedCount: number
    avgCycleTimeDays: number
  }
  aiSummary: {
    executiveSummary: string
    bottlenecks: string[]
    lateAlerts: string[]
    nextWeekFocus: string[]
  } | null
}

export interface AiUsageLog {
  id: string
  projectId: string
  projectName: string
  username: string
  feature: AiFeature
  model: string
  promptTokens: number
  completionTokens: number
  estimatedCostUsd: number
  latencyMs: number
  status: AiUsageStatus
  errorCode?: string | null
  createdAt: string
}

export interface AppNotification {
  id: string
  type: 'MENTION' | 'TASK_OVERDUE' | 'INVITE' | 'WEEKLY_REPORT' | 'TASK_BLOCKED'
  title: string
  body: string
  link: string
  isRead: boolean
  createdAt: string
}

export interface SecurityAuditLog {
  id: string
  actorUsername: string
  action: string
  targetType: string
  targetId: string
  metadataSummary: string
  ipAddress: string
  createdAt: string
}

export interface FlowThroughputPoint {
  week: string
  completed: number
  created: number
}

export interface ColumnCycleTimePoint {
  columnName: string
  avgDays: number
}
