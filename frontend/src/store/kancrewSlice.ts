import { createSlice, type PayloadAction } from '@reduxjs/toolkit'
import {
  MOCK_ACTIVITY_LOGS,
  MOCK_AI_USAGE_LOGS,
  MOCK_COLUMNS,
  MOCK_CONTACTS,
  MOCK_INVITATIONS,
  MOCK_MEMBERS,
  MOCK_NOTIFICATIONS,
  MOCK_PROJECTS,
  MOCK_SECURITY_AUDIT_LOGS,
  MOCK_STORIES,
  MOCK_TASKS,
  MOCK_USERS,
  MOCK_WEBHOOKS,
  MOCK_WEEKLY_REPORTS,
} from '../data/mockData'
import type {
  ActivityLog,
  AiUsageLog,
  AiWeeklyReport,
  AppNotification,
  KanbanColumn,
  Priority,
  Project,
  ProjectInvitation,
  ProjectMember,
  ProjectRole,
  ProjectWebhook,
  SecurityAuditLog,
  TaskCard,
  User,
  UserContact,
  UserStory,
} from '../types/kancrew'

interface KancrewState {
  users: User[]
  projects: Project[]
  members: ProjectMember[]
  columns: KanbanColumn[]
  stories: UserStory[]
  tasks: TaskCard[]
  contacts: UserContact[]
  invitations: ProjectInvitation[]
  webhooks: ProjectWebhook[]
  weeklyReports: AiWeeklyReport[]
  aiUsageLogs: AiUsageLog[]
  notifications: AppNotification[]
  activityLogs: ActivityLog[]
  securityAuditLogs: SecurityAuditLog[]
  globalAiKillSwitch: boolean
}

const initialState: KancrewState = {
  users: MOCK_USERS,
  projects: MOCK_PROJECTS,
  members: MOCK_MEMBERS,
  columns: MOCK_COLUMNS,
  stories: MOCK_STORIES,
  tasks: MOCK_TASKS,
  contacts: MOCK_CONTACTS,
  invitations: MOCK_INVITATIONS,
  webhooks: MOCK_WEBHOOKS,
  weeklyReports: MOCK_WEEKLY_REPORTS,
  aiUsageLogs: MOCK_AI_USAGE_LOGS,
  notifications: MOCK_NOTIFICATIONS,
  activityLogs: MOCK_ACTIVITY_LOGS,
  securityAuditLogs: MOCK_SECURITY_AUDIT_LOGS,
  globalAiKillSwitch: false,
}

const kancrewSlice = createSlice({
  name: 'kancrew',
  initialState,
  reducers: {
    addProject(
      state,
      action: PayloadAction<{ name: string; keyPrefix: string; description: string; ownerId: string }>,
    ) {
      const id = `proj-${Date.now()}`
      const newProj: Project = {
        id,
        keyPrefix: action.payload.keyPrefix.toUpperCase() || 'KC',
        name: action.payload.name,
        description: action.payload.description,
        ownerId: action.payload.ownerId,
        aiEnabled: true,
        allowMemberAi: true,
        aiMonthlyQuota: 100000,
        aiTokensUsedThisMonth: 0,
        emailNotify: true,
        status: 'ACTIVE',
        myRole: 'OWNER',
        memberCount: 1,
        taskCount: 0,
        overdueCount: 0,
        blockedCount: 0,
        createdAt: new Date().toISOString(),
      }
      state.projects.unshift(newProj)
      const defaultCols = ['Backlog', 'To Do', 'Doing', 'Review', 'Done']
      defaultCols.forEach((colName, idx) => {
        state.columns.push({
          id: `${id}-col-${idx}`,
          projectId: id,
          name: colName,
          position: idx,
          wipLimit: colName === 'Doing' ? 3 : null,
          isDoneColumn: colName === 'Done',
        })
      })
    },
    moveTask(
      state,
      action: PayloadAction<{ taskId: string; targetColumnId: string; newPosition?: number }>,
    ) {
      const task = state.tasks.find((t) => t.id === action.payload.taskId)
      if (!task) return
      const prevColId = task.columnId
      task.columnId = action.payload.targetColumnId
      if (prevColId !== action.payload.targetColumnId) {
        task.movedToColumnAt = new Date().toISOString()
      }
      if (action.payload.newPosition !== undefined) {
        task.position = action.payload.newPosition
      }
    },
    addTask(
      state,
      action: PayloadAction<{
        projectId: string
        columnId: string
        title: string
        description?: string
        priority: Priority
        assigneeId?: string | null
        estimateHours?: number | null
        dueDate?: string | null
        createdByAi?: boolean
      }>,
    ) {
      const proj = state.projects.find((p) => p.id === action.payload.projectId)
      const count = state.tasks.filter((t) => t.projectId === action.payload.projectId).length + 1
      const keyPrefix = proj?.keyPrefix ?? 'KC'
      const colTasks = state.tasks.filter((t) => t.columnId === action.payload.columnId)
      state.tasks.push({
        id: `task-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`,
        projectId: action.payload.projectId,
        columnId: action.payload.columnId,
        storyId: null,
        assigneeId: action.payload.assigneeId ?? null,
        taskKey: `${keyPrefix}-${String(count).padStart(2, '0')}`,
        title: action.payload.title,
        description: action.payload.description ?? '',
        priority: action.payload.priority,
        dueDate: action.payload.dueDate ?? null,
        estimateHours: action.payload.estimateHours ?? 2,
        position: colTasks.length,
        isBlocked: false,
        createdByAi: action.payload.createdByAi ?? false,
        movedToColumnAt: new Date().toISOString(),
        subtasks: [],
        comments: [],
      })
      if (proj) proj.taskCount += 1
    },
    updateTask(state, action: PayloadAction<Partial<TaskCard> & { id: string }>) {
      const idx = state.tasks.findIndex((t) => t.id === action.payload.id)
      if (idx !== -1) {
        state.tasks[idx] = { ...state.tasks[idx], ...action.payload }
      }
    },
    toggleSubtask(state, action: PayloadAction<{ taskId: string; subtaskId: string }>) {
      const task = state.tasks.find((t) => t.id === action.payload.taskId)
      const sub = task?.subtasks.find((s) => s.id === action.payload.subtaskId)
      if (sub) sub.isCompleted = !sub.isCompleted
    },
    addSubtask(state, action: PayloadAction<{ taskId: string; title: string }>) {
      const task = state.tasks.find((t) => t.id === action.payload.taskId)
      if (task) {
        task.subtasks.push({
          id: `sub-${Date.now()}`,
          taskId: task.id,
          title: action.payload.title,
          isCompleted: false,
          position: task.subtasks.length,
        })
      }
    },
    addComment(
      state,
      action: PayloadAction<{ taskId: string; userId: string; username: string; fullName: string; content: string }>,
    ) {
      const task = state.tasks.find((t) => t.id === action.payload.taskId)
      if (task) {
        task.comments.push({
          id: `cmt-${Date.now()}`,
          taskId: task.id,
          userId: action.payload.userId,
          username: action.payload.username,
          fullName: action.payload.fullName,
          content: action.payload.content,
          createdAt: new Date().toISOString(),
        })
      }
    },
    addColumn(state, action: PayloadAction<{ projectId: string; name: string; wipLimit: number | null }>) {
      const cols = state.columns.filter((c) => c.projectId === action.payload.projectId)
      state.columns.push({
        id: `col-${Date.now()}`,
        projectId: action.payload.projectId,
        name: action.payload.name,
        position: cols.length,
        wipLimit: action.payload.wipLimit,
        isDoneColumn: false,
      })
    },
    updateColumnWip(state, action: PayloadAction<{ columnId: string; wipLimit: number | null }>) {
      const col = state.columns.find((c) => c.id === action.payload.columnId)
      if (col) col.wipLimit = action.payload.wipLimit
    },
    addContact(state, action: PayloadAction<Omit<UserContact, 'id'>>) {
      state.contacts.push({ id: `cnt-${Date.now()}`, ...action.payload })
    },
    removeContact(state, action: PayloadAction<string>) {
      state.contacts = state.contacts.filter((c) => c.id !== action.payload)
    },
    markNotificationRead(state, action: PayloadAction<string>) {
      const n = state.notifications.find((item) => item.id === action.payload)
      if (n) n.isRead = true
    },
    markAllNotificationsRead(state) {
      state.notifications.forEach((n) => {
        n.isRead = true
      })
    },
    acceptInvitation(state, action: PayloadAction<string>) {
      const inv = state.invitations.find((i) => i.token === action.payload || i.id === action.payload)
      if (inv) inv.status = 'ACCEPTED'
    },
    updateMemberRole(state, action: PayloadAction<{ memberId: string; role: ProjectRole }>) {
      const m = state.members.find((item) => item.id === action.payload.memberId)
      if (m) m.role = action.payload.role
    },
    addWebhook(state, action: PayloadAction<Omit<ProjectWebhook, 'id'>>) {
      state.webhooks.push({ id: `wh-${Date.now()}`, ...action.payload })
    },
    toggleGlobalKillSwitch(state) {
      state.globalAiKillSwitch = !state.globalAiKillSwitch
    },
    toggleProjectAi(state, action: PayloadAction<string>) {
      const p = state.projects.find((item) => item.id === action.payload)
      if (p) p.aiEnabled = !p.aiEnabled
    },
    toggleUserStatus(state, action: PayloadAction<string>) {
      const u = state.users.find((item) => item.id === action.payload)
      if (u) u.status = u.status === 'ACTIVE' ? 'SUSPENDED' : 'ACTIVE'
    },
  },
})

export const {
  addProject,
  moveTask,
  addTask,
  updateTask,
  toggleSubtask,
  addSubtask,
  addComment,
  addColumn,
  updateColumnWip,
  addContact,
  removeContact,
  markNotificationRead,
  markAllNotificationsRead,
  acceptInvitation,
  updateMemberRole,
  addWebhook,
  toggleGlobalKillSwitch,
  toggleProjectAi,
  toggleUserStatus,
} = kancrewSlice.actions

export default kancrewSlice.reducer
