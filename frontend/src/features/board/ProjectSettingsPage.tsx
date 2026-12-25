import React, { useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import {
  ArrowLeft,
  Bell,
  Lock,
  Mail,
  Plus,
  RefreshCw,
  Send,
  ShieldAlert,
  ShieldCheck,
  Sparkles,
  Trash2,
  UserPlus,
  Webhook,
} from 'lucide-react'
import { useDispatch, useSelector } from 'react-redux'
import type { RootState } from '../../store'
import { addWebhook, updateMemberRole } from '../../store/kancrewSlice'
import type {
  Project,
  ProjectMember,
  ProjectRole,
  UserContact,
  WebhookEvent,
  WebhookProvider,
} from '../../types/kancrew'
import { Avatar, RoleBadge, WoodyButton, WoodyModal } from '../../components/ui/WoodyPrimitives'
import { useToast } from '../../components/ui/toastContext'
import { extractApiError } from '../../lib/apiError'
import { validateInviteIdentifier } from '../workspace/projectValidation'
import {
  fetchContacts,
  fetchProjectInvitations,
  fetchProjectMembers,
  inviteCrewPresetApi,
  inviteMemberApi,
  leaveProjectApi,
  removeProjectMemberApi,
  revokeInvitationApi,
  updateMemberRoleApi,
  type ProjectInvitationSummaryDto,
} from '../workspace/workspaceApi'
import {
  createProjectWebhookApi,
  deleteProjectWebhookApi,
  fetchProjectDetailApi,
  fetchProjectWebhooksApi,
  fetchWebhookDeliveriesApi,
  testProjectWebhookApi,
  updateProjectEmailNotifyApi,
  updateProjectWebhookApi,
  type ProjectWebhookDto,
  type WebhookDeliveryLogDto,
} from './webhookApi'
import {
  WEBHOOK_EVENTS,
  WEBHOOK_PROVIDERS,
  validateCreateWebhookForm,
  type WebhookFormErrors,
} from './webhookValidation'

export function ProjectSettingsPage() {
  const { projectId } = useParams<{ projectId: string }>()
  const navigate = useNavigate()
  const dispatch = useDispatch()
  const toast = useToast()
  const currentUser = useSelector((s: RootState) => s.auth.user)
  const accessToken = useSelector((s: RootState) => s.auth.accessToken)
  const storeProject = useSelector((s: RootState) =>
    s.kancrew.projects.find((p) => p.id === projectId),
  )
  const mockMembers = useSelector((s: RootState) =>
    s.kancrew.members.filter((m) => m.projectId === projectId),
  )
  const mockContacts = useSelector((s: RootState) => s.kancrew.contacts)
  const mockWebhooks = useSelector((s: RootState) =>
    s.kancrew.webhooks.filter((w) => w.projectId === projectId),
  )

  const useLiveApi = Boolean(accessToken && accessToken !== 'draft-demo-jwt')

  const [tab, setTab] = useState<'MEMBERS' | 'WEBHOOKS' | 'AI'>('MEMBERS')
  const [liveProject, setLiveProject] = useState<Project | null>(null)
  const [liveMembers, setLiveMembers] = useState<ProjectMember[] | null>(null)
  const [liveContacts, setLiveContacts] = useState<UserContact[] | null>(null)
  const [invitations, setInvitations] = useState<ProjectInvitationSummaryDto[]>([])
  const [liveWebhooks, setLiveWebhooks] = useState<ProjectWebhookDto[]>([])
  const [deliveries, setDeliveries] = useState<WebhookDeliveryLogDto[]>([])
  const [webhooksLoaded, setWebhooksLoaded] = useState(false)

  const project = useLiveApi ? (liveProject ?? storeProject) : storeProject
  const members = useLiveApi ? (liveMembers ?? []) : mockMembers
  const contacts = useLiveApi ? (liveContacts ?? []) : mockContacts
  const webhooks: ProjectWebhookDto[] = useLiveApi ? liveWebhooks : mockWebhooks

  const [inviteQuery, setInviteQuery] = useState('')
  const [inviteError, setInviteError] = useState<string | null>(null)
  const [inviteRole, setInviteRole] = useState<ProjectRole>('MEMBER')
  const [inviteSentMsg, setInviteSentMsg] = useState('')
  const [confirmRemove, setConfirmRemove] = useState<ProjectMember | null>(null)

  const [whName, setWhName] = useState('')
  const [whProvider, setWhProvider] = useState<WebhookProvider>('ZALO_BOT')
  const [whUrl, setWhUrl] = useState('')
  const [whSecret, setWhSecret] = useState('')
  const [whEvents, setWhEvents] = useState<WebhookEvent[]>([
    'TASK_BLOCKED',
    'TASK_OVERDUE',
    'WEEKLY_REPORT_READY',
  ])
  const [whErrors, setWhErrors] = useState<WebhookFormErrors>({})
  const [whSubmitting, setWhSubmitting] = useState(false)
  const [testingWebhookId, setTestingWebhookId] = useState<string | null>(null)
  const [confirmDeleteWebhook, setConfirmDeleteWebhook] = useState<ProjectWebhookDto | null>(null)
  const [togglingEmail, setTogglingEmail] = useState(false)
  const [testResult, setTestResult] = useState<{ ok: boolean; text: string } | null>(null)

  const isOwner = project?.myRole
    ? project.myRole === 'OWNER'
    : currentUser?.id && members.length > 0
      ? members.some((m) => m.userId === currentUser.id && m.role === 'OWNER')
      : true

  useEffect(() => {
    if (!projectId || !useLiveApi) return
    let active = true
    Promise.all([
      fetchProjectDetailApi(projectId).catch(() => null),
      fetchProjectMembers(projectId),
      fetchContacts(),
      fetchProjectInvitations(projectId).catch(() => [] as ProjectInvitationSummaryDto[]),
    ])
      .then(([projDetail, memberList, contactList, invList]) => {
        if (!active) return
        if (projDetail) setLiveProject(projDetail)
        setLiveMembers(memberList)
        setLiveContacts(contactList)
        setInvitations(invList)

        const resolvedRole =
          projDetail?.myRole ??
          memberList.find((m) => m.userId === currentUser?.id)?.role
        if (resolvedRole === 'OWNER') {
          Promise.all([
            fetchProjectWebhooksApi(projectId),
            fetchWebhookDeliveriesApi(projectId),
          ])
            .then(([whList, logList]) => {
              if (!active) return
              setLiveWebhooks(whList)
              setDeliveries(logList)
              setWebhooksLoaded(true)
            })
            .catch(() => {
              if (active) setWebhooksLoaded(true)
            })
        } else {
          setWebhooksLoaded(true)
        }
      })
      .catch((err) => {
        if (!active) return
        toast.error('Không thể tải dữ liệu cài đặt', extractApiError(err).message)
      })
    return () => {
      active = false
    }
  }, [projectId, useLiveApi, currentUser?.id, toast])

  const crewPresetNames = Array.from(
    new Set(
      (useLiveApi ? (liveContacts ?? []) : mockContacts)
        .map((c) => c.groupName?.trim())
        .filter((g): g is string => Boolean(g)),
    ),
  )

  if (!project) {
    return <div className="p-8 text-sm text-[#6B5848]">Không tìm thấy Project.</div>
  }

  const ownerCount = members.filter((m) => m.role === 'OWNER').length

  const handleInviteSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    const check = validateInviteIdentifier(inviteQuery)
    if (!check.valid) {
      setInviteError(check.error ?? 'Định danh không hợp lệ.')
      return
    }
    setInviteError(null)

    if (!useLiveApi) {
      setInviteSentMsg(`Đã gửi lời mời tới ${check.normalized} với vai trò ${inviteRole}.`)
      setInviteQuery('')
      return
    }

    try {
      const res = await inviteMemberApi(project.id, check.normalized, inviteRole)
      setInviteSentMsg(res.message)
      setInviteQuery('')
      const updated = await fetchProjectInvitations(project.id).catch(() => invitations)
      setInvitations(updated)
    } catch (err) {
      const parsed = extractApiError(err)
      setInviteError(parsed.message)
      toast.error('Gửi lời mời thất bại', parsed.message)
    }
  }

  const handleCrewPresetInvite = async (groupName: string) => {
    if (!useLiveApi) {
      const groupMembers = contacts.filter((c) => c.groupName === groupName)
      setInviteSentMsg(
        `Đã gửi lời mời 1-click tới ${groupMembers.length} thành viên thuộc nhóm "${groupName}".`,
      )
      return
    }
    try {
      const res = await inviteCrewPresetApi(project.id, groupName)
      setInviteSentMsg(res.message)
      const updated = await fetchProjectInvitations(project.id).catch(() => invitations)
      setInvitations(updated)
    } catch (err) {
      toast.error('Không thể mời nhóm Crew Preset', extractApiError(err).message)
    }
  }

  const handleRoleChange = async (member: ProjectMember, nextRole: ProjectRole) => {
    if (!useLiveApi) {
      dispatch(updateMemberRole({ memberId: member.id, role: nextRole }))
      return
    }
    try {
      const updated = await updateMemberRoleApi(project.id, member.userId, nextRole)
      setLiveMembers((prev) => (prev ?? []).map((m) => (m.userId === member.userId ? updated : m)))
      toast.success('Đã cập nhật vai trò', `@${member.username} → ${nextRole}`)
    } catch (err) {
      toast.error('Không thể đổi vai trò', extractApiError(err).message)
    }
  }

  const handleConfirmRemove = async () => {
    if (!confirmRemove) return
    const target = confirmRemove
    setConfirmRemove(null)
    const isSelf = currentUser?.id === target.userId

    if (!useLiveApi) {
      setLiveMembers((prev) => (prev ?? []).filter((m) => m.id !== target.id))
      if (isSelf) navigate('/workspace')
      return
    }
    try {
      if (isSelf) {
        await leaveProjectApi(project.id)
        toast.info('Đã rời khỏi project', project.name)
        navigate('/workspace')
      } else {
        await removeProjectMemberApi(project.id, target.userId)
        setLiveMembers((prev) => (prev ?? []).filter((m) => m.userId !== target.userId))
        toast.info('Đã xóa thành viên', `@${target.username}`)
      }
    } catch (err) {
      toast.error('Thao tác thất bại', extractApiError(err).message)
    }
  }

  const handleRevokeInvite = async (invitationId: string) => {
    try {
      await revokeInvitationApi(project.id, invitationId)
      setInvitations((prev) =>
        prev.map((inv) => (inv.id === invitationId ? { ...inv, status: 'REVOKED' } : inv)),
      )
      toast.info('Đã thu hồi lời mời')
    } catch (err) {
      toast.error('Không thể thu hồi lời mời', extractApiError(err).message)
    }
  }

  const toggleNewEvent = (evt: WebhookEvent) => {
    setWhEvents((prev) =>
      prev.includes(evt) ? prev.filter((item) => item !== evt) : [...prev, evt],
    )
    if (whErrors.events) {
      setWhErrors((prev) => ({ ...prev, events: undefined }))
    }
  }

  const refreshDeliveries = async () => {
    if (!useLiveApi || !isOwner) return
    try {
      const rows = await fetchWebhookDeliveriesApi(project.id)
      setDeliveries(rows)
    } catch (err) {
      toast.error('Không thể tải lịch sử gửi webhook', extractApiError(err).message)
    }
  }

  const handleToggleEmailNotify = async () => {
    if (!isOwner) return
    const nextVal = !project.emailNotify
    if (!useLiveApi) {
      toast.info('Chế độ Demo', `Trạng thái email mẫu: ${nextVal ? 'Bật' : 'Tắt'}`)
      return
    }
    setTogglingEmail(true)
    try {
      const updated = await updateProjectEmailNotifyApi(project.id, nextVal)
      setLiveProject(updated)
      toast.success(
        nextVal ? 'Đã bật thông báo Email' : 'Đã tắt thông báo Email',
        project.name,
      )
    } catch (err) {
      toast.error('Không thể cập nhật cài đặt Email', extractApiError(err).message)
    } finally {
      setTogglingEmail(false)
    }
  }

  const handleAddWebhook = async (e: React.FormEvent) => {
    e.preventDefault()
    const check = validateCreateWebhookForm({
      name: whName,
      webhookUrl: whUrl,
      events: whEvents,
      signingSecret: whSecret,
    })
    if (!check.valid) {
      setWhErrors(check.errors)
      return
    }
    setWhErrors({})

    if (!useLiveApi) {
      dispatch(
        addWebhook({
          projectId: project.id,
          name: whName.trim(),
          provider: whProvider,
          webhookUrl: whUrl.trim(),
          events: whEvents,
          isActive: true,
        }),
      )
      setWhName('')
      setWhUrl('')
      setWhSecret('')
      return
    }

    setWhSubmitting(true)
    try {
      const created = await createProjectWebhookApi(project.id, {
        name: whName.trim(),
        provider: whProvider,
        webhookUrl: whUrl.trim(),
        events: whEvents,
        signingSecret: whSecret.trim() || undefined,
        active: true,
      })
      setLiveWebhooks((prev) => [created, ...prev])
      setWhName('')
      setWhUrl('')
      setWhSecret('')
      toast.success('Đã thêm Outgoing Webhook', created.name)
    } catch (err) {
      const parsed = extractApiError(err)
      setWhErrors({
        name: parsed.fieldErrorMap.name,
        webhookUrl: parsed.fieldErrorMap.webhookUrl,
        events: parsed.fieldErrorMap.events,
        signingSecret: parsed.fieldErrorMap.signingSecret,
      })
      toast.error('Không thể tạo Webhook', parsed.message)
    } finally {
      setWhSubmitting(false)
    }
  }

  const handleToggleWebhookActive = async (w: ProjectWebhookDto) => {
    if (!useLiveApi) return
    try {
      const updated = await updateProjectWebhookApi(project.id, w.id, { active: !w.isActive })
      setLiveWebhooks((prev) => prev.map((item) => (item.id === w.id ? updated : item)))
      toast.info(updated.isActive ? 'Đã kích hoạt webhook' : 'Đã tạm dừng webhook', w.name)
    } catch (err) {
      toast.error('Không thể cập nhật webhook', extractApiError(err).message)
    }
  }

  const handleToggleWebhookEvent = async (w: ProjectWebhookDto, evt: WebhookEvent) => {
    if (!useLiveApi) return
    const exists = w.events.includes(evt)
    const nextEvents = exists ? w.events.filter((item) => item !== evt) : [...w.events, evt]
    if (nextEvents.length === 0) {
      toast.warning('Cần ít nhất 1 sự kiện', 'Mỗi webhook phải đăng ký tối thiểu 1 sự kiện.')
      return
    }
    try {
      const updated = await updateProjectWebhookApi(project.id, w.id, { events: nextEvents })
      setLiveWebhooks((prev) => prev.map((item) => (item.id === w.id ? updated : item)))
    } catch (err) {
      toast.error('Không thể cập nhật sự kiện webhook', extractApiError(err).message)
    }
  }

  const handleTestWebhook = async (w: ProjectWebhookDto) => {
    if (!useLiveApi) {
      setTestResult({
        ok: true,
        text: `200 OK — Đã gửi JSON payload mẫu tới ${w.name} (${w.provider})`,
      })
      return
    }
    setTestingWebhookId(w.id)
    try {
      const logEntry = await testProjectWebhookApi(project.id, w.id)
      setDeliveries((prev) => [logEntry, ...prev].slice(0, 30))
      const ok = logEntry.status === 'SUCCESS'
      setTestResult({
        ok,
        text: ok
          ? `HTTP ${logEntry.httpStatus ?? 200} (${logEntry.latencyMs}ms, ${logEntry.attemptCount} lần thử) — Đã gửi payload HMAC thành công tới ${w.name}`
          : `${logEntry.status}${logEntry.httpStatus ? ` (HTTP ${logEntry.httpStatus})` : ''} — ${logEntry.errorMessage ?? 'Không thể gửi payload'}`,
      })
    } catch (err) {
      const parsed = extractApiError(err)
      setTestResult({ ok: false, text: parsed.message })
    } finally {
      setTestingWebhookId(null)
    }
  }

  const handleConfirmDeleteWebhook = async () => {
    if (!confirmDeleteWebhook) return
    const target = confirmDeleteWebhook
    setConfirmDeleteWebhook(null)
    if (!useLiveApi) return
    try {
      await deleteProjectWebhookApi(project.id, target.id)
      setLiveWebhooks((prev) => prev.filter((item) => item.id !== target.id))
      toast.info('Đã xóa Webhook', target.name)
    } catch (err) {
      toast.error('Không thể xóa Webhook', extractApiError(err).message)
    }
  }

  return (
    <div className="p-6 max-w-5xl mx-auto space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div className="flex items-center gap-3">
          <Link
            to={`/projects/${project.id}/board`}
            className="p-2 rounded-lg bg-[#DFD0B8] hover:bg-[#CBB697] text-[#2C1E16]"
            aria-label="Quay lại bảng Kanban"
          >
            <ArrowLeft className="w-4 h-4" />
          </Link>
          <div>
            <h1 className="text-xl font-bold text-[#2C1E16]">Cài đặt Project — {project.name}</h1>
            <p className="text-xs text-[#6B5848]">Quản lý thành viên, Webhook Zalo/Email &amp; cấu hình AI</p>
          </div>
        </div>
      </div>

      {/* Tabs */}
      <div className="flex flex-wrap gap-2 border-b border-[#CBB697] pb-3">
        {[
          { id: 'MEMBERS', label: 'Thành viên & Mời nhóm', icon: UserPlus },
          { id: 'WEBHOOKS', label: 'Email & Zalo Webhook', icon: Bell },
          { id: 'AI', label: 'AI & Quyền hạn', icon: Sparkles },
        ].map((t) => {
          const Icon = t.icon
          return (
            <button
              key={t.id}
              type="button"
              onClick={() => setTab(t.id as typeof tab)}
              className={`inline-flex items-center gap-2 px-4 py-2 rounded-lg text-xs font-semibold transition-colors cursor-pointer ${
                tab === t.id
                  ? 'bg-[#3E2723] text-[#FDF8F0]'
                  : 'bg-[#DFD0B8]/70 text-[#2C1E16] hover:bg-[#DFD0B8]'
              }`}
            >
              <Icon className="w-4 h-4" aria-hidden="true" />
              {t.label}
            </button>
          )
        })}
      </div>

      {tab === 'MEMBERS' && (
        <div className="space-y-5">
          {/* Invite Box */}
          <div className="wood-panel rounded-xl p-5 space-y-4">
            <h2 className="text-sm font-bold text-[#2C1E16]">Mời thành viên mới (Anti-Enumeration)</h2>
            <form onSubmit={(e) => void handleInviteSubmit(e)} noValidate className="flex flex-col sm:flex-row gap-2.5">
              <div className="flex-1">
                <input
                  type="text"
                  value={inviteQuery}
                  onChange={(e) => {
                    setInviteQuery(e.target.value)
                    if (inviteError) setInviteError(null)
                  }}
                  placeholder="Nhập chính xác @username hoặc email..."
                  aria-label="Nhập chính xác @username hoặc email"
                  aria-invalid={Boolean(inviteError)}
                  className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm"
                />
                {inviteError && (
                  <p role="alert" className="text-[11px] text-[#B91C1C] mt-1">
                    {inviteError}
                  </p>
                )}
              </div>
              <select
                value={inviteRole}
                onChange={(e) => setInviteRole(e.target.value as ProjectRole)}
                className="px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm h-fit"
              >
                <option value="MEMBER">MEMBER</option>
                <option value="VIEWER">VIEWER</option>
                <option value="OWNER">OWNER</option>
              </select>
              <WoodyButton type="submit" variant="primary" className="h-fit">
                Gửi lời mời
              </WoodyButton>
            </form>

            {/* 1-click Crew Preset Invite */}
            <div className="pt-3 border-t border-[#E6DAC6] flex flex-wrap items-center gap-2">
              <span className="text-xs font-semibold text-[#6B5848]">Mời nhanh theo Crew Preset:</span>
              {crewPresetNames.map((grp) => (
                <WoodyButton
                  key={grp}
                  type="button"
                  size="sm"
                  variant="secondary"
                  onClick={() => void handleCrewPresetInvite(grp)}
                >
                  <Plus className="w-3.5 h-3.5" aria-hidden="true" />
                  Mời {grp}
                </WoodyButton>
              ))}
            </div>

            {inviteSentMsg && (
              <p className="text-xs font-semibold text-[#3F6212] bg-[#ECFCCB] px-3 py-2 rounded-lg">
                {inviteSentMsg}
              </p>
            )}
          </div>

          {/* Member List + Last Owner Guard */}
          <div className="wood-panel rounded-xl overflow-hidden">
            <div className="px-5 py-3 bg-[#EFE6D5] border-b border-[#CBB697] flex items-center justify-between">
              <h2 className="text-sm font-bold text-[#2C1E16]">Danh sách thành viên ({members.length})</h2>
              <span className="inline-flex items-center gap-1 text-[11px] text-[#6B5848]">
                <ShieldCheck className="w-3.5 h-3.5 text-[#3F6212]" aria-hidden="true" />
                Last Owner Guard đang bật
              </span>
            </div>
            <div className="divide-y divide-[#E6DAC6]">
              {members.map((m) => {
                const isLastOwner = m.role === 'OWNER' && ownerCount <= 1
                return (
                  <div key={m.id} className="p-4 flex items-center justify-between gap-3">
                    <div className="flex items-center gap-3 min-w-0">
                      <Avatar name={m.fullName} username={m.username} />
                      <div className="min-w-0">
                        <p className="text-sm font-semibold text-[#2C1E16] truncate">{m.fullName}</p>
                        <p className="text-xs text-[#6B5848] font-mono-code truncate">
                          @{m.username} · {m.email}
                        </p>
                      </div>
                    </div>
                    <div className="flex items-center gap-2 shrink-0">
                      <RoleBadge role={m.role} />
                      <select
                        aria-label={`Đổi vai trò của ${m.username}`}
                        disabled={isLastOwner}
                        value={m.role}
                        onChange={(e) => void handleRoleChange(m, e.target.value as ProjectRole)}
                        className="px-2 py-1 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs disabled:opacity-50"
                      >
                        <option value="OWNER">OWNER</option>
                        <option value="MEMBER">MEMBER</option>
                        <option value="VIEWER">VIEWER</option>
                      </select>
                      {isLastOwner ? (
                        <span title="Không thể hạ quyền hoặc xóa Owner cuối cùng">
                          <Lock className="w-3.5 h-3.5 text-[#9A8674]" aria-hidden="true" />
                        </span>
                      ) : (
                        <button
                          type="button"
                          onClick={() => setConfirmRemove(m)}
                          aria-label={`Xóa ${m.username} khỏi project`}
                          className="p-1 rounded hover:bg-[#FEE2E2] text-[#9A8674] hover:text-[#B91C1C] cursor-pointer"
                        >
                          <Trash2 className="w-3.5 h-3.5" />
                        </button>
                      )}
                    </div>
                  </div>
                )
              })}
            </div>
          </div>

          {invitations.length > 0 && (
            <div className="wood-panel rounded-xl overflow-hidden">
              <div className="px-5 py-3 bg-[#EFE6D5] border-b border-[#CBB697]">
                <h3 className="text-sm font-bold text-[#2C1E16]">Lời mời đang theo dõi ({invitations.length})</h3>
              </div>
              <div className="divide-y divide-[#E6DAC6]">
                {invitations.map((inv) => (
                  <div key={inv.id} className="p-3.5 flex items-center justify-between gap-3 text-xs">
                    <div className="min-w-0">
                      <p className="font-mono-code font-semibold text-[#2C1E16] truncate">
                        {inv.targetUsername ? `@${inv.targetUsername} · ` : ''}
                        {inv.targetEmail}
                      </p>
                      <p className="text-[#6B5848]">
                        {inv.role} · {inv.status}
                      </p>
                    </div>
                    {inv.status === 'PENDING' && (
                      <WoodyButton size="sm" variant="secondary" onClick={() => void handleRevokeInvite(inv.id)}>
                        Thu hồi
                      </WoodyButton>
                    )}
                  </div>
                ))}
              </div>
            </div>
          )}

          <WoodyModal
            open={Boolean(confirmRemove)}
            onClose={() => setConfirmRemove(null)}
            title={
              confirmRemove && currentUser?.id === confirmRemove.userId
                ? 'Xác nhận rời khỏi Project'
                : 'Xác nhận xóa thành viên'
            }
            subtitle={
              confirmRemove
                ? `Bạn chắc chắn muốn ${currentUser?.id === confirmRemove.userId ? 'rời khỏi project' : `xóa @${confirmRemove.username} khỏi project`}?`
                : undefined
            }
          >
            <div className="flex justify-end gap-2 pt-2">
              <WoodyButton type="button" variant="secondary" onClick={() => setConfirmRemove(null)}>
                Hủy
              </WoodyButton>
              <WoodyButton type="button" variant="danger" onClick={() => void handleConfirmRemove()}>
                Xác nhận
              </WoodyButton>
            </div>
          </WoodyModal>
        </div>
      )}

      {tab === 'WEBHOOKS' && (
        <div className="space-y-5">
          {/* Email Notifications Preference */}
          <div className="wood-panel rounded-xl p-5 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <div className="flex items-start gap-3">
              <Mail className="w-5 h-5 text-[#D97706] shrink-0 mt-0.5" aria-hidden="true" />
              <div>
                <h2 className="text-sm font-bold text-[#2C1E16]">Thông báo Email dự án</h2>
                <p className="text-xs text-[#6B5848] mt-0.5">
                  Tự động gửi email nhắc task quá hạn và tóm tắt báo cáo tuần cho thành viên dự án.
                </p>
              </div>
            </div>
            <WoodyButton
              type="button"
              size="sm"
              variant={project.emailNotify ? 'primary' : 'secondary'}
              disabled={!isOwner || togglingEmail}
              aria-pressed={project.emailNotify}
              onClick={() => void handleToggleEmailNotify()}
            >
              {project.emailNotify ? 'Đang bật Email' : 'Đang tắt Email'}
            </WoodyButton>
          </div>

          {!isOwner ? (
            <div className="wood-panel rounded-xl p-5 flex items-center gap-3 text-xs text-[#6B5848]">
              <ShieldAlert className="w-4 h-4 text-[#D97706] shrink-0" aria-hidden="true" />
              Chỉ <strong className="text-[#2C1E16]">OWNER</strong> của dự án mới được xem và cấu hình Outgoing Webhook / Secret HMAC.
            </div>
          ) : (
            <>
              <div className="wood-panel rounded-xl p-5 space-y-4">
                <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
                  <h2 className="text-sm font-bold text-[#2C1E16] flex items-center gap-2">
                    <Webhook className="w-4 h-4 text-[#D97706]" aria-hidden="true" />
                    Cấu hình Outgoing Webhook (Zalo Bot / Zalo OA / n8n / Generic)
                  </h2>
                  <span className="inline-flex items-center gap-1 text-[11px] text-[#3F6212]">
                    <ShieldCheck className="w-3.5 h-3.5" aria-hidden="true" />
                    SSRF Guard &amp; HMAC X-Kancrew-Signature
                  </span>
                </div>

                {useLiveApi && !webhooksLoaded ? (
                  <p className="text-xs text-[#6B5848]">Đang tải cấu hình webhook...</p>
                ) : webhooks.length === 0 ? (
                  <div className="p-4 rounded-xl bg-[#FAF5EB] border border-dashed border-[#CBB697] text-xs text-[#6B5848]">
                    Chưa có webhook nào được cấu hình. Thêm kênh Zalo Bot, Zalo OA hoặc n8n ở form bên dưới.
                  </div>
                ) : (
                  <div className="space-y-3">
                    {webhooks.map((w) => (
                      <div
                        key={w.id}
                        className="p-4 rounded-xl bg-[#FAF5EB] border border-[#E6DAC6] space-y-3"
                      >
                        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                          <div className="min-w-0">
                            <div className="flex flex-wrap items-center gap-2">
                              <span className="font-bold text-sm text-[#2C1E16]">{w.name}</span>
                              <span className="font-mono-code text-[10px] px-1.5 py-0.5 rounded bg-[#EFE6D5] border border-[#CBB697]">
                                {w.provider}
                              </span>
                              <span
                                className={`text-[10px] font-semibold px-2 py-0.5 rounded-full ${
                                  w.isActive
                                    ? 'bg-[#ECFCCB] text-[#3F6212]'
                                    : 'bg-[#E6DAC6] text-[#6B5848]'
                                }`}
                              >
                                {w.isActive ? 'Active' : 'Paused'}
                              </span>
                              {w.hasCustomSecret && (
                                <span className="text-[10px] font-mono-code px-1.5 py-0.5 rounded bg-[#FEF3C7] text-[#92400E]">
                                  HMAC Secret riêng
                                </span>
                              )}
                            </div>
                            <p className="text-xs font-mono-code text-[#6B5848] mt-1 break-all">
                              {w.webhookUrl}
                            </p>
                          </div>

                          <div className="flex flex-wrap items-center gap-1.5 shrink-0">
                            {useLiveApi && (
                              <WoodyButton
                                type="button"
                                size="sm"
                                variant="secondary"
                                onClick={() => void handleToggleWebhookActive(w)}
                              >
                                {w.isActive ? 'Tạm dừng' : 'Kích hoạt'}
                              </WoodyButton>
                            )}
                            <WoodyButton
                              type="button"
                              size="sm"
                              variant="secondary"
                              disabled={testingWebhookId === w.id}
                              onClick={() => void handleTestWebhook(w)}
                            >
                              <Send className="w-3.5 h-3.5" aria-hidden="true" />
                              {testingWebhookId === w.id ? 'Đang test...' : 'Test Webhook'}
                            </WoodyButton>
                            {useLiveApi && (
                              <button
                                type="button"
                                onClick={() => setConfirmDeleteWebhook(w)}
                                aria-label={`Xóa webhook ${w.name}`}
                                className="p-1.5 rounded-lg hover:bg-[#FEE2E2] text-[#9A8674] hover:text-[#B91C1C] cursor-pointer"
                              >
                                <Trash2 className="w-3.5 h-3.5" />
                              </button>
                            )}
                          </div>
                        </div>

                        <div className="flex flex-wrap items-center gap-1.5 pt-2 border-t border-[#E6DAC6]">
                          <span className="text-[11px] font-semibold text-[#6B5848] mr-1">Sự kiện:</span>
                          {WEBHOOK_EVENTS.map((ev) => {
                            const active = w.events.includes(ev.value)
                            return (
                              <button
                                key={ev.value}
                                type="button"
                                disabled={!useLiveApi}
                                aria-pressed={active}
                                onClick={() => void handleToggleWebhookEvent(w, ev.value)}
                                className={`px-2 py-0.5 rounded-md text-[11px] font-mono-code border cursor-pointer disabled:cursor-default transition-colors ${
                                  active
                                    ? 'bg-[#3E2723] text-[#FDF8F0] border-[#2A1A17]'
                                    : 'bg-[#FFFDF8] text-[#6B5848] border-[#CBB697] hover:bg-[#EFE6D5]'
                                }`}
                              >
                                {ev.value}
                              </button>
                            )
                          })}
                        </div>
                      </div>
                    ))}
                  </div>
                )}

                {testResult && (
                  <div
                    role="status"
                    className={`p-3 rounded-lg border text-xs font-mono-code ${
                      testResult.ok
                        ? 'bg-[#ECFCCB] border-[#84CC16] text-[#3F6212]'
                        : 'bg-[#FEF2F2] border-[#FCA5A5] text-[#B91C1C]'
                    }`}
                  >
                    {testResult.text}
                  </div>
                )}

                <form
                  onSubmit={(e) => void handleAddWebhook(e)}
                  noValidate
                  className="space-y-3 pt-4 border-t border-[#E6DAC6]"
                >
                  <h3 className="text-xs font-bold text-[#2C1E16]">Thêm kênh Webhook mới</h3>
                  <div className="grid grid-cols-1 sm:grid-cols-4 gap-2.5">
                    <div>
                      <label htmlFor="wh-name" className="sr-only">Tên kênh Webhook</label>
                      <input
                        id="wh-name"
                        type="text"
                        value={whName}
                        onChange={(e) => {
                          setWhName(e.target.value)
                          if (whErrors.name) setWhErrors((prev) => ({ ...prev, name: undefined }))
                        }}
                        placeholder="Tên kênh (VD: Zalo PM)"
                        aria-invalid={Boolean(whErrors.name)}
                        className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs"
                      />
                      {whErrors.name && (
                        <p role="alert" className="text-[11px] text-[#B91C1C] mt-1">{whErrors.name}</p>
                      )}
                    </div>

                    <div>
                      <label htmlFor="wh-provider" className="sr-only">Nhà cung cấp</label>
                      <select
                        id="wh-provider"
                        value={whProvider}
                        onChange={(e) => setWhProvider(e.target.value as WebhookProvider)}
                        className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs"
                      >
                        {WEBHOOK_PROVIDERS.map((p) => (
                          <option key={p.value} value={p.value}>
                            {p.value}
                          </option>
                        ))}
                      </select>
                    </div>

                    <div>
                      <label htmlFor="wh-url" className="sr-only">Webhook URL</label>
                      <input
                        id="wh-url"
                        type="url"
                        value={whUrl}
                        onChange={(e) => {
                          setWhUrl(e.target.value)
                          if (whErrors.webhookUrl) {
                            setWhErrors((prev) => ({ ...prev, webhookUrl: undefined }))
                          }
                        }}
                        placeholder="https://bot.zalo.example/webhook/..."
                        aria-invalid={Boolean(whErrors.webhookUrl)}
                        className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs"
                      />
                      {whErrors.webhookUrl && (
                        <p role="alert" className="text-[11px] text-[#B91C1C] mt-1">
                          {whErrors.webhookUrl}
                        </p>
                      )}
                    </div>

                    <div>
                      <label htmlFor="wh-secret" className="sr-only">HMAC Signing Secret</label>
                      <input
                        id="wh-secret"
                        type="password"
                        autoComplete="new-password"
                        value={whSecret}
                        onChange={(e) => setWhSecret(e.target.value)}
                        placeholder="Signing secret (tùy chọn)"
                        className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs"
                      />
                    </div>
                  </div>

                  <div className="flex flex-wrap items-center justify-between gap-3">
                    <div className="flex flex-wrap items-center gap-3">
                      <span className="text-xs font-semibold text-[#6B5848]">Sự kiện kích hoạt:</span>
                      {WEBHOOK_EVENTS.map((ev) => (
                        <label key={ev.value} className="inline-flex items-center gap-1.5 text-xs text-[#2C1E16] cursor-pointer">
                          <input
                            type="checkbox"
                            checked={whEvents.includes(ev.value)}
                            onChange={() => toggleNewEvent(ev.value)}
                            className="accent-[#D97706]"
                          />
                          <span>{ev.label}</span>
                        </label>
                      ))}
                      {whErrors.events && (
                        <p role="alert" className="text-[11px] text-[#B91C1C]">{whErrors.events}</p>
                      )}
                    </div>
                    <WoodyButton type="submit" variant="primary" size="sm" disabled={whSubmitting}>
                      {whSubmitting ? 'Đang lưu...' : 'Thêm Webhook'}
                    </WoodyButton>
                  </div>
                </form>
              </div>

              {/* Delivery Logs History */}
              {useLiveApi && (
                <div className="wood-panel rounded-xl overflow-hidden">
                  <div className="px-5 py-3 bg-[#EFE6D5] border-b border-[#CBB697] flex items-center justify-between">
                    <h3 className="text-sm font-bold text-[#2C1E16]">
                      Lịch sử gửi Webhook gần đây ({deliveries.length})
                    </h3>
                    <WoodyButton
                      type="button"
                      size="sm"
                      variant="secondary"
                      onClick={() => void refreshDeliveries()}
                    >
                      <RefreshCw className="w-3.5 h-3.5" aria-hidden="true" />
                      Làm mới
                    </WoodyButton>
                  </div>
                  {deliveries.length === 0 ? (
                    <div className="p-5 text-xs text-[#6B5848]">
                      Chưa có lượt gửi webhook nào. Bấm &quot;Test Webhook&quot; ở trên để kiểm tra kết nối ngay.
                    </div>
                  ) : (
                    <div className="divide-y divide-[#E6DAC6]">
                      {deliveries.map((d) => (
                        <div key={d.id} className="p-3.5 flex flex-col sm:flex-row sm:items-center justify-between gap-2 text-xs">
                          <div className="space-y-0.5 min-w-0">
                            <div className="flex flex-wrap items-center gap-2">
                              <span
                                className={`px-2 py-0.5 rounded font-mono-code text-[10px] font-bold ${
                                  d.status === 'SUCCESS'
                                    ? 'bg-[#ECFCCB] text-[#3F6212]'
                                    : 'bg-[#FEE2E2] text-[#B91C1C]'
                                }`}
                              >
                                {d.status}
                              </span>
                              <span className="font-mono-code font-semibold text-[#2C1E16]">
                                {d.eventType}
                              </span>
                              {d.isTest && (
                                <span className="px-1.5 py-0.5 rounded bg-[#FEF3C7] text-[#92400E] text-[10px]">
                                  TEST
                                </span>
                              )}
                              {d.httpStatus != null && (
                                <span className="font-mono-code text-[#6B5848]">
                                  HTTP {d.httpStatus}
                                </span>
                              )}
                              <span className="font-mono-code text-[#9A8674]">
                                {d.attemptCount}x · {d.latencyMs}ms
                              </span>
                            </div>
                            {(d.errorMessage || d.responseSnippet) && (
                              <p className="font-mono-code text-[11px] text-[#6B5848] truncate">
                                {d.errorMessage ?? d.responseSnippet}
                              </p>
                            )}
                          </div>
                          <span className="text-[11px] text-[#9A8674] shrink-0">
                            {new Date(d.createdAt).toLocaleString('vi-VN')}
                          </span>
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              )}

              <WoodyModal
                open={Boolean(confirmDeleteWebhook)}
                onClose={() => setConfirmDeleteWebhook(null)}
                title="Xác nhận xóa Webhook"
                subtitle={
                  confirmDeleteWebhook
                    ? `Bạn chắc chắn muốn xóa kênh "${confirmDeleteWebhook.name}" (${confirmDeleteWebhook.provider})?`
                    : undefined
                }
              >
                <div className="flex justify-end gap-2 pt-2">
                  <WoodyButton
                    type="button"
                    variant="secondary"
                    onClick={() => setConfirmDeleteWebhook(null)}
                  >
                    Hủy
                  </WoodyButton>
                  <WoodyButton
                    type="button"
                    variant="danger"
                    onClick={() => void handleConfirmDeleteWebhook()}
                  >
                    Xóa Webhook
                  </WoodyButton>
                </div>
              </WoodyModal>
            </>
          )}
        </div>
      )}

      {tab === 'AI' && (
        <div className="wood-panel rounded-xl p-5 space-y-4">
          <h2 className="text-sm font-bold text-[#2C1E16]">Cấu hình AI &amp; Hạn mức Token</h2>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 text-xs">
            <div className="p-4 rounded-xl bg-[#EFE6D5]/70 border border-[#CBB697] space-y-1">
              <p className="font-semibold text-[#2C1E16]">Cho phép MEMBER chạy AI 1 (Chia Task)</p>
              <p className="text-[#6B5848]">
                Trạng thái hiện tại: <strong>{project.allowMemberAi ? 'Đang bật' : 'Chỉ OWNER'}</strong>
              </p>
            </div>
            <div className="p-4 rounded-xl bg-[#EFE6D5]/70 border border-[#CBB697] space-y-1">
              <p className="font-semibold text-[#2C1E16]">Token đã dùng trong tháng</p>
              <p className="font-mono-code font-bold text-sm text-[#D97706]">
                {project.aiTokensUsedThisMonth.toLocaleString()} / {project.aiMonthlyQuota.toLocaleString()}
              </p>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}
