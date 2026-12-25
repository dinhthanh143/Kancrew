import { useEffect, useState } from 'react'
import {
  Activity,
  Ban,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  FolderKanban,
  Lock,
  Power,
  RefreshCw,
  ShieldAlert,
  SlidersHorizontal,
  Sparkles,
  Users,
} from 'lucide-react'
import { useDispatch, useSelector } from 'react-redux'
import type { RootState } from '../../store'
import { toggleGlobalKillSwitch, toggleProjectAi, toggleUserStatus } from '../../store/kancrewSlice'
import type {
  AiUsageStatus,
  GlobalRole,
  ProjectStatus,
  UserStatus,
} from '../../types/kancrew'
import type { PageResponse } from '../../types/api'
import { RoleBadge, WoodyButton, WoodyModal } from '../../components/ui/WoodyPrimitives'
import { EmptyState, TaskListSkeleton } from '../../components/ui/LoadingAndEmpty'
import { useToast } from '../../components/ui/toastContext'
import { extractApiError } from '../../lib/apiError'
import {
  archiveAdminProjectApi,
  emptyPage,
  fetchAdminAiLogsApi,
  fetchAdminAiSummaryApi,
  fetchAdminAuditLogsApi,
  fetchAdminOverviewApi,
  fetchAdminProjectsApi,
  fetchAdminUsersApi,
  restoreAdminProjectApi,
  updateAdminKillSwitchApi,
  updateAdminProjectAiConfigApi,
  updateAdminUserRoleApi,
  updateAdminUserStatusApi,
  type AdminAiFeature,
  type AdminAiSummaryDto,
  type AdminAiUsageLogDto,
  type AdminAuditLogDto,
  type AdminOverviewDto,
  type AdminProjectMetadataDto,
  type AdminUserDto,
} from './adminApi'
import {
  buildDateRangeIsoParams,
  formatAuditMetadataSummary,
  validateAiQuotaInput,
} from './adminHelpers'

const PAGE_SIZE = 15

function AdminPaginationBar({
  page,
  totalPages,
  totalElements,
  hasPrevious,
  hasNext,
  onPageChange,
}: {
  page: number
  totalPages: number
  totalElements: number
  hasPrevious: boolean
  hasNext: boolean
  onPageChange: (nextPage: number) => void
}) {
  if (totalElements === 0) return null
  return (
    <div className="px-4 py-3 bg-[#FAF5EB] border-t border-[#E6DAC6] flex flex-wrap items-center justify-between gap-2 text-xs text-[#6B5848]">
      <span>
        Trang <strong className="font-mono-code text-[#2C1E16]">{page + 1}</strong> /{' '}
        {Math.max(1, totalPages)} · Tổng{' '}
        <strong className="font-mono-code text-[#2C1E16]">{totalElements}</strong> bản ghi
      </span>
      <div className="flex items-center gap-2">
        <WoodyButton
          type="button"
          size="sm"
          variant="secondary"
          disabled={!hasPrevious}
          onClick={() => onPageChange(Math.max(0, page - 1))}
        >
          <ChevronLeft className="w-3.5 h-3.5" aria-hidden="true" />
          Trước
        </WoodyButton>
        <WoodyButton
          type="button"
          size="sm"
          variant="secondary"
          disabled={!hasNext}
          onClick={() => onPageChange(page + 1)}
        >
          Sau
          <ChevronRight className="w-3.5 h-3.5" aria-hidden="true" />
        </WoodyButton>
      </div>
    </div>
  )
}

export function AdminDashboardPage() {
  const dispatch = useDispatch()
  const toast = useToast()

  const accessToken = useSelector((s: RootState) => s.auth.accessToken)
  const currentUser = useSelector((s: RootState) => s.auth.user)
  const useLiveApi = Boolean(accessToken && accessToken !== 'draft-demo-jwt')

  // Offline demo store selectors
  const mockUsers = useSelector((s: RootState) => s.kancrew.users)
  const mockProjects = useSelector((s: RootState) => s.kancrew.projects)
  const mockTasks = useSelector((s: RootState) => s.kancrew.tasks)
  const mockAiLogs = useSelector((s: RootState) => s.kancrew.aiUsageLogs)
  const mockAuditLogs = useSelector((s: RootState) => s.kancrew.securityAuditLogs)
  const mockKillSwitch = useSelector((s: RootState) => s.kancrew.globalAiKillSwitch)

  const [tab, setTab] = useState<'AI' | 'USERS' | 'PROJECTS' | 'AUDIT'>('AI')
  const [reloadTick, setReloadTick] = useState(0)

  // Live overview state
  const [overview, setOverview] = useState<AdminOverviewDto | null>(null)

  // AI Monitoring state
  const [aiPage, setAiPage] = useState(0)
  const [aiStatusFilter, setAiStatusFilter] = useState<'ALL' | AiUsageStatus>('ALL')
  const [aiFeatureFilter, setAiFeatureFilter] = useState<'ALL' | AdminAiFeature>('ALL')
  const [aiFromDate, setAiFromDate] = useState('')
  const [aiToDate, setAiToDate] = useState('')
  const [aiSummary, setAiSummary] = useState<AdminAiSummaryDto | null>(null)
  const [aiLogsPage, setAiLogsPage] = useState<PageResponse<AdminAiUsageLogDto>>(() =>
    emptyPage(PAGE_SIZE),
  )

  // Users state
  const [usersPage, setUsersPage] = useState(0)
  const [userSearch, setUserSearch] = useState('')
  const [userStatusFilter, setUserStatusFilter] = useState<'ALL' | UserStatus>('ALL')
  const [userRoleFilter, setUserRoleFilter] = useState<'ALL' | GlobalRole>('ALL')
  const [usersPageData, setUsersPageData] = useState<PageResponse<AdminUserDto>>(() =>
    emptyPage(PAGE_SIZE),
  )

  // Projects state
  const [projectsPage, setProjectsPage] = useState(0)
  const [projectSearch, setProjectSearch] = useState('')
  const [projectStatusFilter, setProjectStatusFilter] = useState<'ALL' | ProjectStatus>('ALL')
  const [projectsPageData, setProjectsPageData] = useState<PageResponse<AdminProjectMetadataDto>>(
    () => emptyPage(PAGE_SIZE),
  )

  // Audit logs state
  const [auditPage, setAuditPage] = useState(0)
  const [auditActionFilter, setAuditActionFilter] = useState('')
  const [auditFromDate, setAuditFromDate] = useState('')
  const [auditToDate, setAuditToDate] = useState('')
  const [auditPageData, setAuditPageData] = useState<PageResponse<AdminAuditLogDto>>(() =>
    emptyPage(PAGE_SIZE),
  )

  const [loadedTabKey, setLoadedTabKey] = useState<string | null>(null)

  // Confirm Dialogs & Action Modals
  const [killSwitchModalOpen, setKillSwitchModalOpen] = useState(false)
  const [killSwitchReason, setKillSwitchReason] = useState('')
  const [confirmUserAction, setConfirmUserAction] = useState<
    | { kind: 'STATUS'; user: AdminUserDto; nextStatus: UserStatus }
    | { kind: 'ROLE'; user: AdminUserDto; nextRole: GlobalRole }
    | null
  >(null)
  const [userActionReason, setUserActionReason] = useState('')
  const [confirmProjectStatus, setConfirmProjectStatus] = useState<{
    project: AdminProjectMetadataDto
    nextStatus: ProjectStatus
  } | null>(null)
  const [editingAiProject, setEditingAiProject] = useState<AdminProjectMetadataDto | null>(null)
  const [cfgAiEnabled, setCfgAiEnabled] = useState(true)
  const [cfgAllowMemberAi, setCfgAllowMemberAi] = useState(true)
  const [cfgQuotaInput, setCfgQuotaInput] = useState('100000')
  const [cfgQuotaError, setCfgQuotaError] = useState<string | null>(null)
  const [submittingAction, setSubmittingAction] = useState(false)

  const aiDateCheck = buildDateRangeIsoParams(aiFromDate, aiToDate)
  const auditDateCheck = buildDateRangeIsoParams(auditFromDate, auditToDate)

  const activeRequestKey =
    tab === 'AI'
      ? `AI:${aiPage}:${aiStatusFilter}:${aiFeatureFilter}:${aiFromDate}:${aiToDate}:${reloadTick}`
      : tab === 'USERS'
        ? `USERS:${usersPage}:${userSearch}:${userStatusFilter}:${userRoleFilter}:${reloadTick}`
        : tab === 'PROJECTS'
          ? `PROJECTS:${projectsPage}:${projectSearch}:${projectStatusFilter}:${reloadTick}`
          : `AUDIT:${auditPage}:${auditActionFilter}:${auditFromDate}:${auditToDate}:${reloadTick}`

  const isLoadingTab =
    useLiveApi &&
    loadedTabKey !== activeRequestKey &&
    !(tab === 'AI' && !aiDateCheck.valid) &&
    !(tab === 'AUDIT' && !auditDateCheck.valid)

  // Fetch Overview KPIs
  useEffect(() => {
    if (!useLiveApi) return
    let active = true
    fetchAdminOverviewApi()
      .then((data) => {
        if (!active) return
        setOverview(data)
      })
      .catch((err) => {
        if (!active) return
        toast.error('Không thể tải Overview hệ thống', extractApiError(err).message)
      })
    return () => {
      active = false
    }
  }, [useLiveApi, reloadTick, toast])

  // Fetch Active Tab Data
  useEffect(() => {
    if (!useLiveApi) return
    let active = true

    if (tab === 'AI') {
      const range = buildDateRangeIsoParams(aiFromDate, aiToDate)
      if (!range.valid) return
      Promise.all([
        fetchAdminAiSummaryApi({ from: range.fromIso, to: range.toIso }),
        fetchAdminAiLogsApi({
          status: aiStatusFilter === 'ALL' ? undefined : aiStatusFilter,
          feature: aiFeatureFilter === 'ALL' ? undefined : aiFeatureFilter,
          from: range.fromIso,
          to: range.toIso,
          page: aiPage,
          size: PAGE_SIZE,
        }),
      ])
        .then(([summary, logs]) => {
          if (!active) return
          setAiSummary(summary)
          setAiLogsPage(logs)
          setLoadedTabKey(activeRequestKey)
        })
        .catch((err) => {
          if (!active) return
          toast.error('Không thể tải AI Monitoring', extractApiError(err).message)
          setLoadedTabKey(activeRequestKey)
        })
    } else if (tab === 'USERS') {
      fetchAdminUsersApi({
        q: userSearch.trim() || undefined,
        status: userStatusFilter === 'ALL' ? undefined : userStatusFilter,
        systemRole: userRoleFilter === 'ALL' ? undefined : userRoleFilter,
        page: usersPage,
        size: PAGE_SIZE,
      })
        .then((pageData) => {
          if (!active) return
          setUsersPageData(pageData)
          setLoadedTabKey(activeRequestKey)
        })
        .catch((err) => {
          if (!active) return
          toast.error('Không thể tải danh sách người dùng', extractApiError(err).message)
          setLoadedTabKey(activeRequestKey)
        })
    } else if (tab === 'PROJECTS') {
      fetchAdminProjectsApi({
        q: projectSearch.trim() || undefined,
        status: projectStatusFilter === 'ALL' ? undefined : projectStatusFilter,
        page: projectsPage,
        size: PAGE_SIZE,
      })
        .then((pageData) => {
          if (!active) return
          setProjectsPageData(pageData)
          setLoadedTabKey(activeRequestKey)
        })
        .catch((err) => {
          if (!active) return
          toast.error('Không thể tải Project Metadata', extractApiError(err).message)
          setLoadedTabKey(activeRequestKey)
        })
    } else if (tab === 'AUDIT') {
      const range = buildDateRangeIsoParams(auditFromDate, auditToDate)
      if (!range.valid) return
      fetchAdminAuditLogsApi({
        action: auditActionFilter.trim() || undefined,
        from: range.fromIso,
        to: range.toIso,
        page: auditPage,
        size: PAGE_SIZE,
      })
        .then((pageData) => {
          if (!active) return
          setAuditPageData(pageData)
          setLoadedTabKey(activeRequestKey)
        })
        .catch((err) => {
          if (!active) return
          toast.error('Không thể tải Security Audit Log', extractApiError(err).message)
          setLoadedTabKey(activeRequestKey)
        })
    }

    return () => {
      active = false
    }
  }, [
    useLiveApi,
    tab,
    activeRequestKey,
    aiPage,
    aiStatusFilter,
    aiFeatureFilter,
    aiFromDate,
    aiToDate,
    usersPage,
    userSearch,
    userStatusFilter,
    userRoleFilter,
    projectsPage,
    projectSearch,
    projectStatusFilter,
    auditPage,
    auditActionFilter,
    auditFromDate,
    auditToDate,
    toast,
  ])

  const globalKillSwitch = useLiveApi ? Boolean(overview?.aiKillSwitchEnabled) : mockKillSwitch

  const mockTotalTokens = mockAiLogs.reduce(
    (acc, l) => acc + l.promptTokens + l.completionTokens,
    0,
  )
  const mockTotalCost = mockAiLogs.reduce((acc, l) => acc + l.estimatedCostUsd, 0)

  const handleConfirmKillSwitch = async () => {
    const nextEnabled = !globalKillSwitch
    if (!useLiveApi) {
      dispatch(toggleGlobalKillSwitch())
      setKillSwitchModalOpen(false)
      setKillSwitchReason('')
      return
    }
    setSubmittingAction(true)
    try {
      const res = await updateAdminKillSwitchApi(nextEnabled, killSwitchReason)
      setOverview((prev) =>
        prev
          ? {
              ...prev,
              aiKillSwitchEnabled: res.enabled,
              aiKillSwitchReason: res.reason,
            }
          : prev,
      )
      setKillSwitchModalOpen(false)
      setKillSwitchReason('')
      setReloadTick((t) => t + 1)
      toast.warning(
        res.enabled ? 'Đã BẬT Global AI Kill-Switch' : 'Đã TẮT Global AI Kill-Switch',
        res.reason || undefined,
      )
    } catch (err) {
      toast.error('Không thể cập nhật Kill-Switch', extractApiError(err).message)
    } finally {
      setSubmittingAction(false)
    }
  }

  const handleConfirmUserAction = async () => {
    if (!confirmUserAction) return
    const action = confirmUserAction
    if (!useLiveApi) {
      if (action.kind === 'STATUS') {
        dispatch(toggleUserStatus(action.user.id))
      }
      setConfirmUserAction(null)
      setUserActionReason('')
      return
    }
    setSubmittingAction(true)
    try {
      if (action.kind === 'STATUS') {
        await updateAdminUserStatusApi(action.user.id, action.nextStatus, userActionReason)
        toast.info(
          action.nextStatus === 'SUSPENDED'
            ? `Đã khóa @${action.user.username} & thu hồi toàn bộ phiên`
            : `Đã kích hoạt lại @${action.user.username}`,
        )
      } else {
        await updateAdminUserRoleApi(action.user.id, action.nextRole)
        toast.info(
          `Đã cập nhật quyền @${action.user.username} → ${action.nextRole}`,
        )
      }
      setConfirmUserAction(null)
      setUserActionReason('')
      setReloadTick((t) => t + 1)
    } catch (err) {
      toast.error('Không thể cập nhật tài khoản', extractApiError(err).message)
    } finally {
      setSubmittingAction(false)
    }
  }

  const openProjectAiEditor = (p: AdminProjectMetadataDto) => {
    setEditingAiProject(p)
    setCfgAiEnabled(p.aiEnabled)
    setCfgAllowMemberAi(p.allowMemberAi)
    setCfgQuotaInput(String(p.aiMonthlyQuota))
    setCfgQuotaError(null)
  }

  const handleSaveProjectAiConfig = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!editingAiProject) return
    const quotaCheck = validateAiQuotaInput(cfgQuotaInput)
    if (!quotaCheck.valid || quotaCheck.quota === undefined) {
      setCfgQuotaError(quotaCheck.error ?? 'Quota không hợp lệ.')
      return
    }
    setCfgQuotaError(null)
    if (!useLiveApi) {
      dispatch(toggleProjectAi(editingAiProject.id))
      setEditingAiProject(null)
      return
    }
    setSubmittingAction(true)
    try {
      await updateAdminProjectAiConfigApi(editingAiProject.id, {
        aiEnabled: cfgAiEnabled,
        allowMemberAi: cfgAllowMemberAi,
        aiMonthlyQuota: quotaCheck.quota,
      })
      setEditingAiProject(null)
      setReloadTick((t) => t + 1)
      toast.success('Đã cập nhật cấu hình AI & Quota', editingAiProject.name)
    } catch (err) {
      const parsed = extractApiError(err)
      if (parsed.fieldErrorMap.aiMonthlyQuota) {
        setCfgQuotaError(parsed.fieldErrorMap.aiMonthlyQuota)
      }
      toast.error('Không thể cập nhật AI config', parsed.message)
    } finally {
      setSubmittingAction(false)
    }
  }

  const handleConfirmProjectStatus = async () => {
    if (!confirmProjectStatus) return
    const { project, nextStatus } = confirmProjectStatus
    if (!useLiveApi) {
      setConfirmProjectStatus(null)
      return
    }
    setSubmittingAction(true)
    try {
      if (nextStatus === 'ARCHIVED') {
        await archiveAdminProjectApi(project.id)
        toast.warning('Đã Archive Project', project.name)
      } else {
        await restoreAdminProjectApi(project.id)
        toast.success('Đã khôi phục Project', project.name)
      }
      setConfirmProjectStatus(null)
      setReloadTick((t) => t + 1)
    } catch (err) {
      toast.error('Không thể thay đổi trạng thái project', extractApiError(err).message)
    } finally {
      setSubmittingAction(false)
    }
  }

  // Offline demo filtered lists
  const demoUsersList: AdminUserDto[] = mockUsers
    .filter(
      (u) =>
        (u.username.toLowerCase().includes(userSearch.toLowerCase()) ||
          u.email.toLowerCase().includes(userSearch.toLowerCase())) &&
        (userStatusFilter === 'ALL' || u.status === userStatusFilter) &&
        (userRoleFilter === 'ALL' || u.systemRole === userRoleFilter),
    )
    .map((u) => ({
      id: u.id,
      username: u.username,
      email: u.email,
      fullName: u.fullName,
      avatarUrl: u.avatarUrl ?? null,
      systemRole: u.systemRole,
      status: u.status,
      emailVerified: true,
      lockedUntil: null,
      createdAt: new Date().toISOString(),
      updatedAt: new Date().toISOString(),
    }))

  const demoProjectsList: AdminProjectMetadataDto[] = mockProjects
    .filter(
      (p) =>
        (p.name.toLowerCase().includes(projectSearch.toLowerCase()) ||
          p.keyPrefix.toLowerCase().includes(projectSearch.toLowerCase())) &&
        (projectStatusFilter === 'ALL' || p.status === projectStatusFilter),
    )
    .map((p) => ({
      id: p.id,
      keyPrefix: p.keyPrefix,
      name: p.name,
      ownerId: p.ownerId,
      ownerUsername: mockUsers.find((u) => u.id === p.ownerId)?.username ?? 'owner',
      status: p.status,
      aiEnabled: p.aiEnabled,
      allowMemberAi: p.allowMemberAi,
      aiMonthlyQuota: p.aiMonthlyQuota,
      aiTokensUsedThisMonth: p.aiTokensUsedThisMonth,
      memberCount: p.memberCount,
      taskCount: p.taskCount,
      createdAt: new Date().toISOString(),
      updatedAt: new Date().toISOString(),
    }))

  const effectiveAiLogs: AdminAiUsageLogDto[] = useLiveApi
    ? aiLogsPage.content
    : mockAiLogs
        .filter(
          (l) =>
            (aiStatusFilter === 'ALL' || l.status === aiStatusFilter) &&
            (aiFeatureFilter === 'ALL' || l.feature === aiFeatureFilter),
        )
        .map((l) => ({
          ...l,
          userId: null,
          errorCode: l.errorCode ?? null,
        }))

  const effectiveUsers = useLiveApi ? usersPageData.content : demoUsersList
  const effectiveProjects = useLiveApi ? projectsPageData.content : demoProjectsList
  const effectiveAuditLogs: AdminAuditLogDto[] = useLiveApi
    ? auditPageData.content
    : mockAuditLogs
        .filter((a) =>
          !auditActionFilter.trim()
            ? true
            : a.action.toLowerCase().includes(auditActionFilter.trim().toLowerCase()),
        )
        .map((a) => ({
          id: a.id,
          actorUserId: null,
          actorUsername: a.actorUsername,
          action: a.action,
          targetType: a.targetType,
          targetId: a.targetId,
          metadata: a.metadataSummary ? { summary: a.metadataSummary } : null,
          ipAddress: a.ipAddress,
          createdAt: a.createdAt,
        }))

  return (
    <div className="p-6 max-w-7xl mx-auto space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-[#2C1E16] flex items-center gap-2">
            <ShieldAlert className="w-6 h-6 text-[#B45309]" aria-hidden="true" />
            System Admin Console
          </h1>
          <p className="text-sm text-[#6B5848] mt-0.5">
            Giám sát hệ thống, AI Quota/Kill-Switch, Quản lý tài khoản &amp; Nhật ký bảo mật (Metadata only).
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {useLiveApi && (
            <WoodyButton
              type="button"
              variant="secondary"
              size="sm"
              onClick={() => setReloadTick((t) => t + 1)}
            >
              <RefreshCw className="w-3.5 h-3.5" aria-hidden="true" />
              Làm mới
            </WoodyButton>
          )}
          <WoodyButton
            type="button"
            variant={globalKillSwitch ? 'secondary' : 'danger'}
            onClick={() => {
              setKillSwitchReason(overview?.aiKillSwitchReason ?? '')
              setKillSwitchModalOpen(true)
            }}
          >
            <Power className="w-4 h-4" aria-hidden="true" />
            {globalKillSwitch ? 'Tắt AI Kill-Switch (Khôi phục AI)' : 'Bật AI Kill-Switch Khẩn Cấp'}
          </WoodyButton>
        </div>
      </div>

      {globalKillSwitch && (
        <div
          role="status"
          className="p-3.5 rounded-xl bg-[#FEF2F2] border border-[#FCA5A5] text-xs text-[#B91C1C] flex items-center gap-2 font-medium"
        >
          <ShieldAlert className="w-4 h-4 shrink-0" aria-hidden="true" />
          <span>
            <strong>GLOBAL AI KILL-SWITCH ĐANG BẬT:</strong> Toàn bộ lời gọi LLM trên hệ thống đang bị chặn tức thì.
            {overview?.aiKillSwitchReason ? ` Lý do: ${overview.aiKillSwitchReason}` : ''}
          </span>
        </div>
      )}

      {/* Overview KPIs */}
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
        {[
          {
            label: 'Tổng Người dùng',
            value: useLiveApi ? (overview?.totalUsers ?? 0) : mockUsers.length,
            sub: useLiveApi
              ? `DAU/MAU: ${overview?.dau ?? 0} / ${overview?.mau ?? 0} · Suspended: ${overview?.suspendedUsers ?? 0}`
              : 'DAU/MAU: Demo',
            icon: Users,
          },
          {
            label: 'Tổng Project',
            value: useLiveApi ? (overview?.totalProjects ?? 0) : mockProjects.length,
            sub: useLiveApi
              ? `Active: ${overview?.activeProjects ?? 0} · Archived: ${overview?.archivedProjects ?? 0}`
              : 'Metadata Oversight',
            icon: FolderKanban,
          },
          {
            label: 'Tổng Task hệ thống',
            value: useLiveApi ? (overview?.totalTasks ?? 0) : mockTasks.length,
            sub: 'Aggregate count (No content read)',
            icon: Activity,
          },
          {
            label: 'AI Tokens (30 ngày)',
            value: (useLiveApi ? (overview?.aiTokensLast30Days ?? 0) : mockTotalTokens).toLocaleString(),
            sub: useLiveApi
              ? `$${Number(overview?.aiEstimatedCostUsdLast30Days ?? 0).toFixed(5)} USD · ${overview?.aiErrorOrFallbackCountLast30Days ?? 0} lỗi`
              : `$${mockTotalCost.toFixed(5)} USD`,
            icon: Sparkles,
          },
        ].map((kpi) => {
          const Icon = kpi.icon
          return (
            <div key={kpi.label} className="wood-panel rounded-xl p-4 space-y-1.5">
              <div className="flex items-center justify-between text-xs text-[#6B5848]">
                <span>{kpi.label}</span>
                <Icon className="w-4 h-4 text-[#D97706]" aria-hidden="true" />
              </div>
              <p className="text-2xl font-bold font-mono-code text-[#2C1E16]">{kpi.value}</p>
              <p className="text-[11px] text-[#6B5848]">{kpi.sub}</p>
            </div>
          )
        })}
      </div>

      {/* Tabs */}
      <div className="flex flex-wrap gap-2 border-b border-[#CBB697] pb-3">
        {[
          { id: 'AI', label: 'AI Monitoring & Logs' },
          { id: 'USERS', label: 'User Management' },
          { id: 'PROJECTS', label: 'Project Oversight (Metadata)' },
          { id: 'AUDIT', label: 'Security Audit Log' },
        ].map((t) => (
          <button
            key={t.id}
            type="button"
            onClick={() => setTab(t.id as typeof tab)}
            className={`px-4 py-2 rounded-lg text-xs font-semibold transition-colors cursor-pointer ${
              tab === t.id
                ? 'bg-[#3E2723] text-[#FDF8F0]'
                : 'bg-[#DFD0B8]/70 text-[#2C1E16] hover:bg-[#DFD0B8]'
            }`}
          >
            {t.label}
          </button>
        ))}
      </div>

      {tab === 'AI' && (
        <div className="space-y-4">
          {useLiveApi && aiSummary && (
            <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 text-xs">
              <div className="wood-panel rounded-xl p-3">
                <span className="text-[#6B5848]">Số lượt gọi (trong kỳ lọc)</span>
                <p className="text-lg font-bold font-mono-code text-[#2C1E16]">
                  {aiSummary.totalRequests.toLocaleString()}
                </p>
              </div>
              <div className="wood-panel rounded-xl p-3">
                <span className="text-[#6B5848]">Tổng Tokens</span>
                <p className="text-lg font-bold font-mono-code text-[#2C1E16]">
                  {aiSummary.totalTokens.toLocaleString()}
                </p>
              </div>
              <div className="wood-panel rounded-xl p-3">
                <span className="text-[#6B5848]">Chi phí ước tính</span>
                <p className="text-lg font-bold font-mono-code text-[#B45309]">
                  ${Number(aiSummary.totalEstimatedCostUsd).toFixed(5)}
                </p>
              </div>
              <div className="wood-panel rounded-xl p-3">
                <span className="text-[#6B5848]">Tỷ lệ Fallback / Lỗi</span>
                <p className="text-lg font-bold font-mono-code text-[#B91C1C]">
                  {aiSummary.errorRatePercent}% ({aiSummary.failureOrFallbackCount})
                </p>
              </div>
            </div>
          )}

          <div className="wood-panel rounded-xl overflow-hidden">
            <div className="p-4 bg-[#EFE6D5] border-b border-[#CBB697] flex flex-col lg:flex-row lg:items-center justify-between gap-3">
              <div>
                <h2 className="text-sm font-bold text-[#2C1E16]">AI Usage &amp; Reliability Logs</h2>
                <p className="text-[11px] text-[#6B5848]">Timeout chuẩn: 25s · Max Retry: 2</p>
              </div>

              <div className="flex flex-wrap items-center gap-2 text-xs">
                <select
                  aria-label="Lọc trạng thái AI"
                  value={aiStatusFilter}
                  onChange={(e) => {
                    setAiStatusFilter(e.target.value as 'ALL' | AiUsageStatus)
                    setAiPage(0)
                  }}
                  className="px-2.5 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697]"
                >
                  <option value="ALL">Mọi trạng thái</option>
                  <option value="SUCCESS">SUCCESS</option>
                  <option value="RETRY_SUCCESS">RETRY_SUCCESS</option>
                  <option value="FALLBACK">FALLBACK</option>
                  <option value="FAILED">FAILED</option>
                </select>
                <select
                  aria-label="Lọc tính năng AI"
                  value={aiFeatureFilter}
                  onChange={(e) => {
                    setAiFeatureFilter(e.target.value as 'ALL' | AdminAiFeature)
                    setAiPage(0)
                  }}
                  className="px-2.5 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697]"
                >
                  <option value="ALL">Mọi tính năng</option>
                  <option value="STORY_BREAKDOWN">STORY_BREAKDOWN</option>
                  <option value="WEEKLY_REPORT">WEEKLY_REPORT</option>
                  <option value="BOARD_COPILOT">BOARD_COPILOT</option>
                </select>
                <input
                  type="date"
                  aria-label="AI logs từ ngày"
                  value={aiFromDate}
                  onChange={(e) => {
                    setAiFromDate(e.target.value)
                    setAiPage(0)
                  }}
                  className="px-2.5 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697]"
                />
                <span className="text-[#6B5848]">→</span>
                <input
                  type="date"
                  aria-label="AI logs đến ngày"
                  value={aiToDate}
                  onChange={(e) => {
                    setAiToDate(e.target.value)
                    setAiPage(0)
                  }}
                  className="px-2.5 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697]"
                />
              </div>
            </div>

            {!aiDateCheck.valid && (
              <p role="alert" className="px-4 py-2 text-xs text-[#B91C1C] bg-[#FEF2F2]">
                {aiDateCheck.error}
              </p>
            )}

            {isLoadingTab ? (
              <div className="p-4">
                <TaskListSkeleton rows={5} />
              </div>
            ) : effectiveAiLogs.length === 0 ? (
              <div className="p-6">
                <EmptyState
                  icon={Sparkles}
                  title="Chưa có AI usage log khớp bộ lọc"
                  description="Thử thay đổi khoảng thời gian hoặc trạng thái lọc."
                />
              </div>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs">
                  <thead className="bg-[#FAF5EB] border-b border-[#E6DAC6] text-[#6B5848]">
                    <tr>
                      <th className="p-3">Project</th>
                      <th className="p-3">User</th>
                      <th className="p-3">Feature</th>
                      <th className="p-3">Tokens</th>
                      <th className="p-3">Cost</th>
                      <th className="p-3">Latency</th>
                      <th className="p-3">Status</th>
                      <th className="p-3">Thời gian</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-[#E6DAC6]">
                    {effectiveAiLogs.map((log) => (
                      <tr key={log.id}>
                        <td className="p-3 font-medium text-[#2C1E16]">{log.projectName}</td>
                        <td className="p-3 font-mono-code">@{log.username}</td>
                        <td className="p-3 font-mono-code">{log.feature}</td>
                        <td className="p-3 font-mono-code">
                          {(log.promptTokens + log.completionTokens).toLocaleString()}
                        </td>
                        <td className="p-3 font-mono-code">
                          ${Number(log.estimatedCostUsd ?? 0).toFixed(5)}
                        </td>
                        <td className="p-3 font-mono-code">{log.latencyMs}ms</td>
                        <td className="p-3">
                          <span
                            className={`px-2 py-0.5 rounded font-mono-code text-[11px] font-semibold ${
                              log.status === 'SUCCESS'
                                ? 'bg-[#ECFCCB] text-[#3F6212]'
                                : log.status === 'RETRY_SUCCESS'
                                  ? 'bg-[#FEF3C7] text-[#B45309]'
                                  : 'bg-[#FEE2E2] text-[#B91C1C]'
                            }`}
                          >
                            {log.status}
                          </span>
                        </td>
                        <td className="p-3 text-[#6B5848] whitespace-nowrap">
                          {new Date(log.createdAt).toLocaleString('vi-VN')}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}

            {useLiveApi && (
              <AdminPaginationBar
                page={aiLogsPage.page}
                totalPages={aiLogsPage.totalPages}
                totalElements={aiLogsPage.totalElements}
                hasPrevious={aiLogsPage.hasPrevious}
                hasNext={aiLogsPage.hasNext}
                onPageChange={setAiPage}
              />
            )}
          </div>
        </div>
      )}

      {tab === 'USERS' && (
        <div className="wood-panel rounded-xl overflow-hidden">
          <div className="p-4 bg-[#EFE6D5] border-b border-[#CBB697] flex flex-col lg:flex-row lg:items-center justify-between gap-3">
            <h2 className="text-sm font-bold text-[#2C1E16]">
              Quản lý tài khoản ({useLiveApi ? usersPageData.totalElements : effectiveUsers.length})
            </h2>
            <div className="flex flex-wrap items-center gap-2 text-xs">
              <input
                type="text"
                aria-label="Tìm người dùng theo @username hoặc email"
                value={userSearch}
                onChange={(e) => {
                  setUserSearch(e.target.value)
                  setUsersPage(0)
                }}
                placeholder="Tìm theo @username hoặc email..."
                className="px-3 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697] w-full sm:w-56"
              />
              <select
                aria-label="Lọc trạng thái tài khoản"
                value={userStatusFilter}
                onChange={(e) => {
                  setUserStatusFilter(e.target.value as 'ALL' | UserStatus)
                  setUsersPage(0)
                }}
                className="px-2.5 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697]"
              >
                <option value="ALL">Mọi trạng thái</option>
                <option value="ACTIVE">ACTIVE</option>
                <option value="SUSPENDED">SUSPENDED</option>
              </select>
              <select
                aria-label="Lọc quyền hệ thống"
                value={userRoleFilter}
                onChange={(e) => {
                  setUserRoleFilter(e.target.value as 'ALL' | GlobalRole)
                  setUsersPage(0)
                }}
                className="px-2.5 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697]"
              >
                <option value="ALL">Mọi vai trò</option>
                <option value="STANDARD_USER">STANDARD_USER</option>
                <option value="SYSTEM_ADMIN">SYSTEM_ADMIN</option>
              </select>
            </div>
          </div>

          {isLoadingTab ? (
            <div className="p-4">
              <TaskListSkeleton rows={5} />
            </div>
          ) : effectiveUsers.length === 0 ? (
            <div className="p-6">
              <EmptyState
                icon={Users}
                title="Không tìm thấy người dùng phù hợp"
                description="Kiểm tra từ khóa @username, email hoặc bộ lọc trạng thái."
              />
            </div>
          ) : (
            <div className="divide-y divide-[#E6DAC6]">
              {effectiveUsers.map((u) => {
                const isSelf = currentUser?.id === u.id
                return (
                  <div
                    key={u.id}
                    className="p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3"
                  >
                    <div className="min-w-0">
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="font-semibold text-sm text-[#2C1E16]">{u.fullName}</span>
                        <RoleBadge role={u.systemRole} />
                        {isSelf && (
                          <span className="text-[10px] px-1.5 py-0.5 rounded bg-[#EFE6D5] border border-[#CBB697] text-[#5D4037]">
                            Tài khoản hiện tại
                          </span>
                        )}
                      </div>
                      <p className="text-xs font-mono-code text-[#6B5848] truncate">
                        @{u.username} · {u.email}
                      </p>
                    </div>
                    <div className="flex flex-wrap items-center gap-2 shrink-0">
                      <span
                        className={`text-xs font-semibold px-2 py-0.5 rounded ${
                          u.status === 'ACTIVE'
                            ? 'bg-[#ECFCCB] text-[#3F6212]'
                            : 'bg-[#FEE2E2] text-[#B91C1C]'
                        }`}
                      >
                        {u.status}
                      </span>
                      {useLiveApi && (
                        <WoodyButton
                          type="button"
                          size="sm"
                          variant="secondary"
                          disabled={isSelf}
                          title={isSelf ? 'Không thể tự thay đổi vai trò của chính mình' : undefined}
                          onClick={() =>
                            setConfirmUserAction({
                              kind: 'ROLE',
                              user: u,
                              nextRole:
                                u.systemRole === 'SYSTEM_ADMIN'
                                  ? 'STANDARD_USER'
                                  : 'SYSTEM_ADMIN',
                            })
                          }
                        >
                          {u.systemRole === 'SYSTEM_ADMIN' ? 'Thu hồi Admin' : 'Cấp Admin'}
                        </WoodyButton>
                      )}
                      <WoodyButton
                        type="button"
                        size="sm"
                        variant={u.status === 'ACTIVE' ? 'danger' : 'secondary'}
                        disabled={isSelf}
                        title={isSelf ? 'Không thể tự khóa tài khoản của chính mình' : undefined}
                        onClick={() =>
                          setConfirmUserAction({
                            kind: 'STATUS',
                            user: u,
                            nextStatus: u.status === 'ACTIVE' ? 'SUSPENDED' : 'ACTIVE',
                          })
                        }
                      >
                        {u.status === 'ACTIVE' ? (
                          <>
                            <Ban className="w-3.5 h-3.5" aria-hidden="true" /> Suspend
                          </>
                        ) : (
                          <>
                            <CheckCircle2 className="w-3.5 h-3.5" aria-hidden="true" /> Activate
                          </>
                        )}
                      </WoodyButton>
                    </div>
                  </div>
                )
              })}
            </div>
          )}

          {useLiveApi && (
            <AdminPaginationBar
              page={usersPageData.page}
              totalPages={usersPageData.totalPages}
              totalElements={usersPageData.totalElements}
              hasPrevious={usersPageData.hasPrevious}
              hasNext={usersPageData.hasNext}
              onPageChange={setUsersPage}
            />
          )}
        </div>
      )}

      {tab === 'PROJECTS' && (
        <div className="wood-panel rounded-xl overflow-hidden">
          <div className="p-4 bg-[#EFE6D5] border-b border-[#CBB697] flex flex-col lg:flex-row lg:items-center justify-between gap-3">
            <div>
              <h2 className="text-sm font-bold text-[#2C1E16]">
                Project Oversight (Chỉ hiển thị Metadata)
              </h2>
              <p className="text-[11px] text-[#6B5848] flex items-center gap-1">
                <Lock className="w-3 h-3 text-[#3F6212]" aria-hidden="true" />
                Privacy Guard: Không truy cập nội dung bảng, cột, task hay bình luận
              </p>
            </div>
            <div className="flex flex-wrap items-center gap-2 text-xs">
              <input
                type="text"
                aria-label="Tìm project theo tên hoặc key prefix"
                value={projectSearch}
                onChange={(e) => {
                  setProjectSearch(e.target.value)
                  setProjectsPage(0)
                }}
                placeholder="Tìm tên project hoặc mã prefix..."
                className="px-3 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697] w-full sm:w-56"
              />
              <select
                aria-label="Lọc trạng thái project"
                value={projectStatusFilter}
                onChange={(e) => {
                  setProjectStatusFilter(e.target.value as 'ALL' | ProjectStatus)
                  setProjectsPage(0)
                }}
                className="px-2.5 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697]"
              >
                <option value="ALL">Mọi trạng thái</option>
                <option value="ACTIVE">ACTIVE</option>
                <option value="ARCHIVED">ARCHIVED</option>
              </select>
            </div>
          </div>

          {isLoadingTab ? (
            <div className="p-4">
              <TaskListSkeleton rows={5} />
            </div>
          ) : effectiveProjects.length === 0 ? (
            <div className="p-6">
              <EmptyState
                icon={FolderKanban}
                title="Không có project phù hợp"
                description="Thử thay đổi từ khóa tìm kiếm hoặc trạng thái lọc."
              />
            </div>
          ) : (
            <div className="divide-y divide-[#E6DAC6]">
              {effectiveProjects.map((p) => (
                <div
                  key={p.id}
                  className="p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3"
                >
                  <div>
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-mono-code text-xs font-bold px-1.5 py-0.5 rounded bg-[#EFE6D5] border border-[#CBB697]">
                        {p.keyPrefix}
                      </span>
                      <span className="font-semibold text-sm text-[#2C1E16]">{p.name}</span>
                      <span
                        className={`text-[10px] font-semibold px-2 py-0.5 rounded-full ${
                          p.status === 'ACTIVE'
                            ? 'bg-[#ECFCCB] text-[#3F6212]'
                            : 'bg-[#E6DAC6] text-[#6B5848]'
                        }`}
                      >
                        {p.status}
                      </span>
                    </div>
                    <p className="text-xs text-[#6B5848] mt-1 font-mono-code">
                      Owner: @{p.ownerUsername} · Members: {p.memberCount} · Tasks: {p.taskCount} · AI Quota:{' '}
                      {p.aiTokensUsedThisMonth.toLocaleString()}/{p.aiMonthlyQuota.toLocaleString()}
                    </p>
                  </div>

                  <div className="flex flex-wrap items-center gap-2 shrink-0">
                    <WoodyButton
                      type="button"
                      size="sm"
                      variant="secondary"
                      onClick={() => openProjectAiEditor(p)}
                    >
                      <SlidersHorizontal className="w-3.5 h-3.5" aria-hidden="true" />
                      AI &amp; Quota
                    </WoodyButton>
                    {useLiveApi && (
                      <WoodyButton
                        type="button"
                        size="sm"
                        variant={p.status === 'ACTIVE' ? 'danger' : 'primary'}
                        onClick={() =>
                          setConfirmProjectStatus({
                            project: p,
                            nextStatus: p.status === 'ACTIVE' ? 'ARCHIVED' : 'ACTIVE',
                          })
                        }
                      >
                        {p.status === 'ACTIVE' ? 'Archive' : 'Restore'}
                      </WoodyButton>
                    )}
                  </div>
                </div>
              ))}
            </div>
          )}

          {useLiveApi && (
            <AdminPaginationBar
              page={projectsPageData.page}
              totalPages={projectsPageData.totalPages}
              totalElements={projectsPageData.totalElements}
              hasPrevious={projectsPageData.hasPrevious}
              hasNext={projectsPageData.hasNext}
              onPageChange={setProjectsPage}
            />
          )}
        </div>
      )}

      {tab === 'AUDIT' && (
        <div className="wood-panel rounded-xl overflow-hidden">
          <div className="p-4 bg-[#EFE6D5] border-b border-[#CBB697] flex flex-col lg:flex-row lg:items-center justify-between gap-3">
            <h2 className="text-sm font-bold text-[#2C1E16]">Security Audit Log (Append-Only)</h2>
            <div className="flex flex-wrap items-center gap-2 text-xs">
              <input
                type="text"
                aria-label="Lọc theo hành động audit"
                value={auditActionFilter}
                onChange={(e) => {
                  setAuditActionFilter(e.target.value)
                  setAuditPage(0)
                }}
                placeholder="Lọc action (VD: USER_SUSPENDED)..."
                className="px-3 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697] w-full sm:w-56"
              />
              <input
                type="date"
                aria-label="Audit logs từ ngày"
                value={auditFromDate}
                onChange={(e) => {
                  setAuditFromDate(e.target.value)
                  setAuditPage(0)
                }}
                className="px-2.5 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697]"
              />
              <span className="text-[#6B5848]">→</span>
              <input
                type="date"
                aria-label="Audit logs đến ngày"
                value={auditToDate}
                onChange={(e) => {
                  setAuditToDate(e.target.value)
                  setAuditPage(0)
                }}
                className="px-2.5 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697]"
              />
            </div>
          </div>

          {!auditDateCheck.valid && (
            <p role="alert" className="px-4 py-2 text-xs text-[#B91C1C] bg-[#FEF2F2]">
              {auditDateCheck.error}
            </p>
          )}

          {isLoadingTab ? (
            <div className="p-4">
              <TaskListSkeleton rows={5} />
            </div>
          ) : effectiveAuditLogs.length === 0 ? (
            <div className="p-6">
              <EmptyState
                icon={ShieldAlert}
                title="Chưa có bản ghi Security Audit phù hợp"
                description="Thay đổi bộ lọc action hoặc khoảng ngày để kiểm tra lịch sử."
              />
            </div>
          ) : (
            <div className="divide-y divide-[#E6DAC6]">
              {effectiveAuditLogs.map((a) => (
                <div
                  key={a.id}
                  className="p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-2 text-xs"
                >
                  <div>
                    <span className="font-mono-code font-bold text-[#2C1E16]">{a.action}</span>
                    <span className="text-[#6B5848]">
                      {' '}
                      bởi <span className="font-mono-code font-semibold">@{a.actorUsername}</span> ·{' '}
                      {a.targetType}
                      {a.targetId ? `(${a.targetId.slice(0, 8)}...)` : ''} —{' '}
                      {formatAuditMetadataSummary(a.metadata)}
                    </span>
                  </div>
                  <span className="font-mono-code text-[11px] text-[#9A8674] shrink-0">
                    IP: {a.ipAddress ?? '—'} · {new Date(a.createdAt).toLocaleString('vi-VN')}
                  </span>
                </div>
              ))}
            </div>
          )}

          {useLiveApi && (
            <AdminPaginationBar
              page={auditPageData.page}
              totalPages={auditPageData.totalPages}
              totalElements={auditPageData.totalElements}
              hasPrevious={auditPageData.hasPrevious}
              hasNext={auditPageData.hasNext}
              onPageChange={setAuditPage}
            />
          )}
        </div>
      )}

      {/* Confirm Global AI Kill-Switch Modal */}
      <WoodyModal
        open={killSwitchModalOpen}
        onClose={() => setKillSwitchModalOpen(false)}
        title={globalKillSwitch ? 'Tắt AI Kill-Switch (Khôi phục AI)?' : 'Bật AI Kill-Switch Khẩn Cấp?'}
        subtitle={
          globalKillSwitch
            ? 'Hệ thống sẽ cho phép các dự án sử dụng tính năng AI trở lại theo quota từng project.'
            : 'Mọi lời gọi Story Breakdown, Weekly Report AI và Board Copilot trên toàn hệ thống sẽ bị chặn ngay lập tức (503 AI_DISABLED).'
        }
      >
        <div className="space-y-4">
          <div>
            <label htmlFor="ks-reason" className="block text-xs font-semibold text-[#2C1E16] mb-1">
              Lý do ghi vào Audit Log (tùy chọn)
            </label>
            <input
              id="ks-reason"
              type="text"
              maxLength={300}
              value={killSwitchReason}
              onChange={(e) => setKillSwitchReason(e.target.value)}
              placeholder="VD: Kiểm soát chi phí / Bảo trì model..."
              className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs"
            />
          </div>
          <div className="flex justify-end gap-2">
            <WoodyButton
              type="button"
              variant="secondary"
              onClick={() => setKillSwitchModalOpen(false)}
            >
              Hủy
            </WoodyButton>
            <WoodyButton
              type="button"
              variant={globalKillSwitch ? 'primary' : 'danger'}
              disabled={submittingAction}
              onClick={() => void handleConfirmKillSwitch()}
            >
              {submittingAction ? 'Đang xử lý...' : 'Xác nhận'}
            </WoodyButton>
          </div>
        </div>
      </WoodyModal>

      {/* Confirm User Suspend/Activate or Role Change Modal */}
      <WoodyModal
        open={Boolean(confirmUserAction)}
        onClose={() => {
          setConfirmUserAction(null)
          setUserActionReason('')
        }}
        title={
          confirmUserAction?.kind === 'STATUS'
            ? confirmUserAction.nextStatus === 'SUSPENDED'
              ? `Khóa tài khoản @${confirmUserAction.user.username}?`
              : `Mở khóa tài khoản @${confirmUserAction.user.username}?`
            : confirmUserAction
              ? `Đổi quyền @${confirmUserAction.user.username} → ${confirmUserAction.nextRole}?`
              : ''
        }
        subtitle={
          confirmUserAction?.kind === 'STATUS' && confirmUserAction.nextStatus === 'SUSPENDED'
            ? 'Toàn bộ Refresh Token của tài khoản này sẽ bị thu hồi ngay lập tức và không thể đăng nhập.'
            : 'Thao tác này sẽ được ghi nhận vào Security Audit Log.'
        }
      >
        <div className="space-y-4">
          {confirmUserAction?.kind === 'STATUS' && confirmUserAction.nextStatus === 'SUSPENDED' && (
            <div>
              <label htmlFor="user-suspend-reason" className="block text-xs font-semibold text-[#2C1E16] mb-1">
                Lý do khóa (tùy chọn)
              </label>
              <input
                id="user-suspend-reason"
                type="text"
                maxLength={300}
                value={userActionReason}
                onChange={(e) => setUserActionReason(e.target.value)}
                placeholder="VD: Vi phạm chính sách sử dụng..."
                className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs"
              />
            </div>
          )}
          <div className="flex justify-end gap-2">
            <WoodyButton
              type="button"
              variant="secondary"
              onClick={() => {
                setConfirmUserAction(null)
                setUserActionReason('')
              }}
            >
              Hủy
            </WoodyButton>
            <WoodyButton
              type="button"
              variant={
                confirmUserAction?.kind === 'STATUS' && confirmUserAction.nextStatus === 'SUSPENDED'
                  ? 'danger'
                  : 'primary'
              }
              disabled={submittingAction}
              onClick={() => void handleConfirmUserAction()}
            >
              {submittingAction ? 'Đang xử lý...' : 'Xác nhận'}
            </WoodyButton>
          </div>
        </div>
      </WoodyModal>

      {/* Edit Project AI Config & Quota Modal */}
      <WoodyModal
        open={Boolean(editingAiProject)}
        onClose={() => setEditingAiProject(null)}
        title={`Cấu hình AI & Quota — ${editingAiProject?.keyPrefix ?? ''}`}
        subtitle={editingAiProject?.name}
      >
        <form onSubmit={(e) => void handleSaveProjectAiConfig(e)} noValidate className="space-y-4 text-xs">
          <label className="flex items-center justify-between gap-2 p-3 rounded-lg bg-[#FAF5EB] border border-[#E6DAC6] cursor-pointer">
            <span className="font-semibold text-[#2C1E16]">Bật tính năng AI cho Project</span>
            <input
              type="checkbox"
              checked={cfgAiEnabled}
              onChange={(e) => setCfgAiEnabled(e.target.checked)}
              className="accent-[#D97706]"
            />
          </label>
          <label className="flex items-center justify-between gap-2 p-3 rounded-lg bg-[#FAF5EB] border border-[#E6DAC6] cursor-pointer">
            <span className="font-semibold text-[#2C1E16]">Cho phép MEMBER chạy AI</span>
            <input
              type="checkbox"
              checked={cfgAllowMemberAi}
              onChange={(e) => setCfgAllowMemberAi(e.target.checked)}
              className="accent-[#D97706]"
            />
          </label>
          <div>
            <label htmlFor="project-ai-quota" className="block font-semibold text-[#2C1E16] mb-1">
              Hạn mức Token hàng tháng
            </label>
            <input
              id="project-ai-quota"
              type="number"
              min={0}
              max={100_000_000}
              value={cfgQuotaInput}
              onChange={(e) => {
                setCfgQuotaInput(e.target.value)
                if (cfgQuotaError) setCfgQuotaError(null)
              }}
              aria-invalid={Boolean(cfgQuotaError)}
              className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] font-mono-code"
            />
            {cfgQuotaError && (
              <p role="alert" className="text-[11px] text-[#B91C1C] mt-1">{cfgQuotaError}</p>
            )}
          </div>
          <div className="flex justify-end gap-2">
            <WoodyButton type="button" variant="secondary" onClick={() => setEditingAiProject(null)}>
              Hủy
            </WoodyButton>
            <WoodyButton type="submit" variant="primary" disabled={submittingAction}>
              {submittingAction ? 'Đang lưu...' : 'Lưu cấu hình'}
            </WoodyButton>
          </div>
        </form>
      </WoodyModal>

      {/* Confirm Archive / Restore Project Modal */}
      <WoodyModal
        open={Boolean(confirmProjectStatus)}
        onClose={() => setConfirmProjectStatus(null)}
        title={
          confirmProjectStatus?.nextStatus === 'ARCHIVED'
            ? `Archive project "${confirmProjectStatus.project.name}"?`
            : `Khôi phục project "${confirmProjectStatus?.project.name ?? ''}"?`
        }
        subtitle={
          confirmProjectStatus?.nextStatus === 'ARCHIVED'
            ? 'Project bị archive sẽ chuyển sang chỉ đọc và khóa chạy AI.'
            : 'Project sẽ hoạt động trở lại bình thường.'
        }
      >
        <div className="flex justify-end gap-2 pt-2">
          <WoodyButton
            type="button"
            variant="secondary"
            onClick={() => setConfirmProjectStatus(null)}
          >
            Hủy
          </WoodyButton>
          <WoodyButton
            type="button"
            variant={confirmProjectStatus?.nextStatus === 'ARCHIVED' ? 'danger' : 'primary'}
            disabled={submittingAction}
            onClick={() => void handleConfirmProjectStatus()}
          >
            {submittingAction ? 'Đang xử lý...' : 'Xác nhận'}
          </WoodyButton>
        </div>
      </WoodyModal>
    </div>
  )
}
