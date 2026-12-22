import React, { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import {
  AlertTriangle,
  ArrowRight,
  FolderPlus,
  MailCheck,
  Sparkles,
  Upload,
  Users,
} from 'lucide-react'
import { useDispatch, useSelector } from 'react-redux'
import type { RootState } from '../../store'
import { acceptInvitation, addProject } from '../../store/kancrewSlice'
import type { Project } from '../../types/kancrew'
import { RoleBadge, WoodyButton, WoodyModal } from '../../components/ui/WoodyPrimitives'
import { EmptyState, WorkspaceSkeleton } from '../../components/ui/LoadingAndEmpty'
import { useToast } from '../../components/ui/toastContext'
import { extractApiError } from '../../lib/apiError'
import { normalizeKeyPrefix, validateProjectForm } from './projectValidation'
import {
  acceptInvitationById,
  createProjectApi,
  fetchMyProjects,
  fetchPendingInvitations,
  type ProjectInvitationSummaryDto,
} from './workspaceApi'

export function WorkspaceDashboardPage() {
  const navigate = useNavigate()
  const dispatch = useDispatch()
  const toast = useToast()
  const user = useSelector((s: RootState) => s.auth.user)
  const accessToken = useSelector((s: RootState) => s.auth.accessToken)
  const mockProjects = useSelector((s: RootState) => s.kancrew.projects)
  const mockInvitations = useSelector((s: RootState) => s.kancrew.invitations)

  const useLiveApi = Boolean(accessToken && accessToken !== 'draft-demo-jwt')

  const [liveProjects, setLiveProjects] = useState<Project[] | null>(null)
  const [livePendingInvites, setLivePendingInvites] = useState<ProjectInvitationSummaryDto[] | null>(null)
  const [loading, setLoading] = useState(useLiveApi)

  const projects = useLiveApi ? (liveProjects ?? []) : mockProjects
  const pendingInvites = useLiveApi
    ? (livePendingInvites ?? [])
    : mockInvitations
        .filter((i) => i.status === 'PENDING')
        .map((i) => ({
          id: i.id,
          projectId: i.projectId,
          projectName: i.projectName,
          invitedByUsername: i.invitedByUsername,
          targetEmail: i.targetEmail,
          targetUsername: i.targetUsername,
          role: i.role,
          status: i.status,
          expiresAt: i.expiresAt,
        }))

  const [createOpen, setCreateOpen] = useState(false)
  const [name, setName] = useState('')
  const [keyPrefix, setKeyPrefix] = useState('KC')
  const [description, setDescription] = useState('')
  const [formErrors, setFormErrors] = useState<Record<string, string>>({})
  const [submitting, setSubmitting] = useState(false)

  useEffect(() => {
    if (!useLiveApi) return
    let active = true
    Promise.all([fetchMyProjects(), fetchPendingInvitations()])
      .then(([projList, invList]) => {
        if (!active) return
        setLiveProjects(projList)
        setLivePendingInvites(invList)
      })
      .catch((err) => {
        if (!active) return
        toast.error('Không thể tải Workspace', extractApiError(err).message)
      })
      .finally(() => {
        if (active) setLoading(false)
      })
    return () => {
      active = false
    }
  }, [useLiveApi, toast])

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault()
    const check = validateProjectForm({ name, keyPrefix, description })
    if (!check.valid) {
      setFormErrors(check.errors)
      return
    }
    setFormErrors({})

    const normalizedPrefix = normalizeKeyPrefix(keyPrefix || 'KC')
    if (!useLiveApi) {
      dispatch(
        addProject({
          name: name.trim(),
          keyPrefix: normalizedPrefix,
          description: description.trim(),
          ownerId: user?.id ?? '11111111-1111-1111-1111-111111111102',
        }),
      )
      toast.success('Đã tạo project mới', `${name.trim()} (${normalizedPrefix}) đã sẵn sàng trên bảng gỗ.`)
      setName('')
      setDescription('')
      setCreateOpen(false)
      return
    }

    setSubmitting(true)
    try {
      const created = await createProjectApi({
        name: name.trim(),
        keyPrefix: normalizedPrefix,
        description: description.trim() || undefined,
        createDefaultColumns: true,
      })
      setLiveProjects((prev) => [created, ...(prev ?? [])])
      toast.success('Đã tạo project mới', `${created.name} (${created.keyPrefix}) đã sẵn sàng trên bảng gỗ.`)
      setName('')
      setKeyPrefix('KC')
      setDescription('')
      setCreateOpen(false)
    } catch (err) {
      const parsed = extractApiError(err)
      if (Object.keys(parsed.fieldErrorMap).length > 0) {
        setFormErrors(parsed.fieldErrorMap)
      }
      toast.error('Tạo project thất bại', parsed.message)
    } finally {
      setSubmitting(false)
    }
  }

  const handleAcceptInvite = async (invite: ProjectInvitationSummaryDto) => {
    if (!useLiveApi) {
      const mockMatch = mockInvitations.find((i) => i.id === invite.id)
      if (mockMatch) dispatch(acceptInvitation(mockMatch.token))
      toast.success('Đã tham gia project', `Chào mừng bạn đến với ${invite.projectName}.`)
      navigate(`/projects/${invite.projectId}/board`)
      return
    }

    try {
      await acceptInvitationById(invite.id)
      setLivePendingInvites((prev) => (prev ?? []).filter((i) => i.id !== invite.id))
      toast.success('Đã tham gia project', `Chào mừng bạn đến với ${invite.projectName}.`)
      navigate(`/projects/${invite.projectId}/board`)
    } catch (err) {
      toast.error('Không thể chấp nhận lời mời', extractApiError(err).message)
    }
  }

  return (
    <div className="p-6 max-w-7xl mx-auto space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-[#2C1E16]">Workspace của {user?.fullName}</h1>
          <p className="text-sm text-[#6B5848] mt-0.5">
            Quản lý các bảng Kanban dự án, theo dõi tiến độ và cộng tác cùng đội ngũ.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2.5">
          {projects[0] && (
            <WoodyButton
              variant="secondary"
              onClick={() => navigate(`/projects/${projects[0].id}/board?openImport=1`)}
            >
              <Upload className="w-4 h-4" aria-hidden="true" />
              Import Board (Trello / CSV)
            </WoodyButton>
          )}
          <WoodyButton variant="primary" onClick={() => setCreateOpen(true)}>
            <FolderPlus className="w-4 h-4" aria-hidden="true" />
            Tạo Project mới
          </WoodyButton>
        </div>
      </div>

      {pendingInvites.length > 0 && (
        <div className="rounded-xl bg-[#FEF3C7] border border-[#F59E0B]/50 p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3 shadow-xs">
          <div className="flex items-start gap-3">
            <MailCheck className="w-5 h-5 text-[#B45309] shrink-0 mt-0.5" aria-hidden="true" />
            <div>
              <p className="text-sm font-semibold text-[#2C1E16]">
                Bạn có {pendingInvites.length} lời mời tham gia Project đang chờ
              </p>
              <p className="text-xs text-[#6B5848]">
                <span className="font-mono-code font-semibold">@{pendingInvites[0].invitedByUsername}</span> mời
                bạn vào <strong>{pendingInvites[0].projectName}</strong> với vai trò{' '}
                <strong>{pendingInvites[0].role}</strong>.
              </p>
            </div>
          </div>
          <div className="flex items-center gap-2">
            <WoodyButton size="sm" variant="primary" onClick={() => void handleAcceptInvite(pendingInvites[0])}>
              Chấp nhận ngay
            </WoodyButton>
          </div>
        </div>
      )}

      {loading ? (
        <WorkspaceSkeleton />
      ) : projects.length === 0 ? (
        <EmptyState
          icon={FolderPlus}
          title="Chưa có Project Kanban nào"
          description="Tạo bảng Kanban gỗ đầu tiên cho nhóm của bạn hoặc nhập nhanh dữ liệu từ Trello JSON / CSV."
          action={
            <WoodyButton variant="primary" onClick={() => setCreateOpen(true)}>
              <FolderPlus className="w-4 h-4" aria-hidden="true" />
              Tạo Project đầu tiên
            </WoodyButton>
          }
        />
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-5">
          {projects.map((project) => (
            <div key={project.id} className="wood-card rounded-xl p-5 flex flex-col justify-between gap-4">
              <div className="space-y-3">
                <div className="flex items-start justify-between gap-2">
                  <div className="flex items-center gap-2">
                    <span className="font-mono-code text-xs font-bold px-2 py-0.5 rounded bg-[#EFE6D5] text-[#5D4037] border border-[#CBB697]">
                      {project.keyPrefix}
                    </span>
                    <RoleBadge role={project.myRole} />
                  </div>
                  {project.aiEnabled && (
                    <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[11px] font-medium bg-[#FEF3C7] text-[#B45309] border border-[#F59E0B]/30">
                      <Sparkles className="w-3 h-3" aria-hidden="true" />
                      AI Ready
                    </span>
                  )}
                </div>

                <div>
                  <Link
                    to={`/projects/${project.id}/board`}
                    className="text-lg font-bold text-[#2C1E16] hover:text-[#B45309] transition-colors"
                  >
                    {project.name}
                  </Link>
                  <p className="text-xs text-[#6B5848] mt-1 line-clamp-2">{project.description}</p>
                </div>
              </div>

              <div className="space-y-3 pt-3 border-t border-[#E6DAC6]">
                <div className="flex items-center justify-between text-xs text-[#6B5848]">
                  <span className="inline-flex items-center gap-1">
                    <Users className="w-3.5 h-3.5" aria-hidden="true" />
                    {project.memberCount} thành viên
                  </span>
                  <span className="font-mono-code">{project.taskCount} tasks</span>
                  {(project.overdueCount > 0 || project.blockedCount > 0) && (
                    <span className="inline-flex items-center gap-1 text-[#B91C1C] font-medium">
                      <AlertTriangle className="w-3.5 h-3.5" aria-hidden="true" />
                      {project.overdueCount} trễ · {project.blockedCount} tắc
                    </span>
                  )}
                </div>

                <div className="flex items-center gap-2">
                  <Link
                    to={`/projects/${project.id}/board`}
                    className="flex-1 inline-flex items-center justify-center gap-1.5 px-3 py-2 rounded-lg bg-[#3E2723] hover:bg-[#2A1A17] text-[#FDF8F0] text-xs font-semibold transition-colors"
                  >
                    Mở Bảng Kanban
                    <ArrowRight className="w-3.5 h-3.5" aria-hidden="true" />
                  </Link>
                  {project.myRole === 'OWNER' && (
                    <Link
                      to={`/projects/${project.id}/settings`}
                      className="px-3 py-2 rounded-lg bg-[#EFE6D5] hover:bg-[#DFD0B8] text-[#2C1E16] text-xs font-medium border border-[#CBB697] transition-colors"
                    >
                      Cài đặt
                    </Link>
                  )}
                </div>
              </div>
            </div>
          ))}
        </div>
      )}

      <WoodyModal
        open={createOpen}
        onClose={() => {
          setCreateOpen(false)
          setFormErrors({})
        }}
        title="Tạo Project Kanban Mới"
        subtitle="Khởi tạo bảng gỗ với bộ cột chuẩn (Backlog → To Do → Doing → Review → Done)"
      >
        <form onSubmit={(e) => void handleCreate(e)} noValidate className="space-y-4">
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            <div className="sm:col-span-2">
              <label htmlFor="proj-name" className="block text-xs font-semibold text-[#2C1E16] mb-1">
                Tên Project
              </label>
              <input
                id="proj-name"
                type="text"
                maxLength={150}
                value={name}
                onChange={(e) => {
                  setName(e.target.value)
                  if (formErrors.name) setFormErrors((prev) => ({ ...prev, name: '' }))
                }}
                placeholder="VD: Kancrew Sprint 3"
                aria-invalid={Boolean(formErrors.name)}
                className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm text-[#2C1E16] focus:outline-none focus:border-[#D97706]"
              />
              {formErrors.name && (
                <p role="alert" className="text-[11px] text-[#B91C1C] mt-1">
                  {formErrors.name}
                </p>
              )}
            </div>
            <div>
              <label htmlFor="proj-key" className="block text-xs font-semibold text-[#2C1E16] mb-1">
                Mã Key (Prefix)
              </label>
              <input
                id="proj-key"
                type="text"
                maxLength={10}
                value={keyPrefix}
                onChange={(e) => {
                  setKeyPrefix(e.target.value.toUpperCase())
                  if (formErrors.keyPrefix) setFormErrors((prev) => ({ ...prev, keyPrefix: '' }))
                }}
                aria-invalid={Boolean(formErrors.keyPrefix)}
                className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm font-mono-code text-[#2C1E16] focus:outline-none focus:border-[#D97706]"
              />
              {formErrors.keyPrefix && (
                <p role="alert" className="text-[11px] text-[#B91C1C] mt-1">
                  {formErrors.keyPrefix}
                </p>
              )}
            </div>
          </div>
          <div>
            <label htmlFor="proj-desc" className="block text-xs font-semibold text-[#2C1E16] mb-1">
              Mô tả ngắn
            </label>
            <textarea
              id="proj-desc"
              rows={3}
              maxLength={2000}
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              placeholder="Mục tiêu và phạm vi của dự án..."
              className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm text-[#2C1E16] focus:outline-none focus:border-[#D97706]"
            />
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <WoodyButton type="button" variant="secondary" onClick={() => setCreateOpen(false)}>
              Hủy
            </WoodyButton>
            <WoodyButton type="submit" variant="primary" disabled={submitting}>
              {submitting ? 'Đang tạo...' : 'Tạo Project'}
            </WoodyButton>
          </div>
        </form>
      </WoodyModal>
    </div>
  )
}
