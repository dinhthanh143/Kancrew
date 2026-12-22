import React, { useEffect, useMemo, useState } from 'react'
import { Layers, Plus, Trash2, UserPlus, Users } from 'lucide-react'
import { useDispatch, useSelector } from 'react-redux'
import type { RootState } from '../../store'
import { addContact, removeContact } from '../../store/kancrewSlice'
import type { ProjectRole, UserContact } from '../../types/kancrew'
import { Avatar, RoleBadge, WoodyButton, WoodyModal } from '../../components/ui/WoodyPrimitives'
import { EmptyState, TaskListSkeleton } from '../../components/ui/LoadingAndEmpty'
import { useToast } from '../../components/ui/toastContext'
import { extractApiError } from '../../lib/apiError'
import { validateContactForm } from './projectValidation'
import {
  createContactApi,
  deleteContactApi,
  fetchContacts,
  fetchRecentCollaborators,
  type RecentCollaboratorDto,
} from './workspaceApi'

export function ContactsPage() {
  const dispatch = useDispatch()
  const toast = useToast()
  const user = useSelector((s: RootState) => s.auth.user)
  const accessToken = useSelector((s: RootState) => s.auth.accessToken)
  const mockContacts = useSelector((s: RootState) => s.kancrew.contacts)
  const mockMembers = useSelector((s: RootState) => s.kancrew.members)

  const useLiveApi = Boolean(accessToken && accessToken !== 'draft-demo-jwt')

  const [liveContacts, setLiveContacts] = useState<UserContact[] | null>(null)
  const [liveCollaborators, setLiveCollaborators] = useState<RecentCollaboratorDto[] | null>(null)
  const [loading, setLoading] = useState(useLiveApi)

  const recentCollaborators = useLiveApi
    ? (liveCollaborators ?? [])
    : mockMembers.map((m) => ({
        userId: m.userId,
        username: m.username,
        fullName: m.fullName,
        email: m.email,
        sharedProjectCount: 1,
      }))

  const [addOpen, setAddOpen] = useState(false)
  const [aliasName, setAliasName] = useState('')
  const [username, setUsername] = useState('')
  const [email, setEmail] = useState('')
  const [defaultRole, setDefaultRole] = useState<ProjectRole>('MEMBER')
  const [groupName, setGroupName] = useState('Core Dev Crew')
  const [formErrors, setFormErrors] = useState<Record<string, string>>({})
  const [submitting, setSubmitting] = useState(false)
  const [pendingDelete, setPendingDelete] = useState<UserContact | null>(null)

  useEffect(() => {
    if (!useLiveApi) return
    let active = true
    Promise.all([fetchContacts(), fetchRecentCollaborators()])
      .then(([cntList, collabList]) => {
        if (!active) return
        setLiveContacts(cntList)
        setLiveCollaborators(collabList)
      })
      .catch((err) => {
        if (!active) return
        toast.error('Không thể tải danh bạ', extractApiError(err).message)
      })
      .finally(() => {
        if (active) setLoading(false)
      })
    return () => {
      active = false
    }
  }, [useLiveApi, toast])

  const crewGroups = useMemo(() => {
    const source = useLiveApi ? (liveContacts ?? []) : mockContacts
    const map = new Map<string, UserContact[]>()
    source.forEach((c) => {
      const g = c.groupName || 'Chưa phân nhóm'
      map.set(g, [...(map.get(g) ?? []), c])
    })
    return Array.from(map.entries())
  }, [useLiveApi, liveContacts, mockContacts])

  const handleAdd = async (e: React.FormEvent) => {
    e.preventDefault()
    const check = validateContactForm({ aliasName, email, username, groupName })
    if (!check.valid) {
      setFormErrors(check.errors)
      return
    }
    setFormErrors({})

    const cleanUsername = username.replace(/^@+/, '').trim() || null
    const cleanGroup = groupName.trim() || null

    if (!useLiveApi) {
      dispatch(
        addContact({
          ownerUserId: user?.id ?? '11111111-1111-1111-1111-111111111102',
          aliasName: aliasName.trim(),
          email: email.trim().toLowerCase(),
          username: cleanUsername,
          defaultRole,
          groupName: cleanGroup,
        }),
      )
      setAliasName('')
      setUsername('')
      setEmail('')
      setAddOpen(false)
      toast.success('Đã thêm liên hệ', `${aliasName.trim()} đã được lưu vào danh bạ của bạn.`)
      return
    }

    setSubmitting(true)
    try {
      const created = await createContactApi({
        aliasName: aliasName.trim(),
        email: email.trim().toLowerCase(),
        username: cleanUsername,
        defaultRole,
        groupName: cleanGroup,
      })
      setLiveContacts((prev) => [...(prev ?? []), created])
      setAliasName('')
      setUsername('')
      setEmail('')
      setAddOpen(false)
      toast.success('Đã thêm liên hệ', `${created.aliasName} đã được lưu vào danh bạ.`)
    } catch (err) {
      const parsed = extractApiError(err)
      if (parsed.code === 'CONTACT_ALREADY_EXISTS') {
        setFormErrors({ email: 'Email này đã có trong danh bạ cá nhân.' })
      } else if (Object.keys(parsed.fieldErrorMap).length > 0) {
        setFormErrors(parsed.fieldErrorMap)
      }
      toast.error('Không thể thêm liên hệ', parsed.message)
    } finally {
      setSubmitting(false)
    }
  }

  const handleConfirmDelete = async () => {
    if (!pendingDelete) return
    const target = pendingDelete
    setPendingDelete(null)

    if (!useLiveApi) {
      dispatch(removeContact(target.id))
      toast.info('Đã xóa liên hệ', target.aliasName)
      return
    }
    try {
      await deleteContactApi(target.id)
      setLiveContacts((prev) => (prev ?? []).filter((c) => c.id !== target.id))
      toast.info('Đã xóa liên hệ', target.aliasName)
    } catch (err) {
      toast.error('Không thể xóa liên hệ', extractApiError(err).message)
    }
  }

  const handleQuickSave = async (collab: RecentCollaboratorDto) => {
    if (!useLiveApi) {
      dispatch(
        addContact({
          ownerUserId: user?.id ?? '11111111-1111-1111-1111-111111111102',
          contactUserId: collab.userId,
          aliasName: collab.fullName,
          email: collab.email,
          username: collab.username,
          defaultRole: 'MEMBER',
          groupName: 'Core Dev Crew',
        }),
      )
      toast.success('Đã lưu liên hệ', collab.fullName)
      return
    }
    try {
      const created = await createContactApi({
        aliasName: collab.fullName,
        email: collab.email,
        username: collab.username,
        defaultRole: 'MEMBER',
        groupName: 'Core Dev Crew',
      })
      setLiveContacts((prev) => [...(prev ?? []), created])
      toast.success('Đã lưu vào danh bạ', collab.fullName)
    } catch (err) {
      toast.warning('Chưa thể lưu', extractApiError(err).message)
    }
  }

  return (
    <div className="p-6 max-w-6xl mx-auto space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-[#2C1E16]">Danh bạ cá nhân &amp; Crew Presets</h1>
          <p className="text-sm text-[#6B5848] mt-0.5">
            Lưu cộng tác viên quen thuộc và gom nhóm mẫu để mời cả nhóm vào Project chỉ với 1 click.
          </p>
        </div>
        <WoodyButton variant="primary" onClick={() => setAddOpen(true)}>
          <UserPlus className="w-4 h-4" aria-hidden="true" />
          Thêm liên hệ
        </WoodyButton>
      </div>

      {loading ? (
        <TaskListSkeleton rows={4} />
      ) : crewGroups.length === 0 ? (
        <EmptyState
          icon={Users}
          title="Danh bạ cá nhân đang trống"
          description="Lưu lại @username và email của đồng đội vào từng Crew Preset để mời cả nhóm vào Project chỉ với 1 click."
          action={
            <WoodyButton variant="primary" onClick={() => setAddOpen(true)}>
              <UserPlus className="w-4 h-4" aria-hidden="true" />
              Thêm liên hệ đầu tiên
            </WoodyButton>
          }
        />
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          {crewGroups.map(([group, list]) => (
            <div key={group} className="wood-panel rounded-xl p-5 space-y-3">
              <div className="flex items-center justify-between">
                <div className="flex items-center gap-2">
                  <Layers className="w-4 h-4 text-[#D97706]" aria-hidden="true" />
                  <h2 className="font-bold text-base text-[#2C1E16]">{group}</h2>
                </div>
                <span className="text-xs font-mono-code px-2 py-0.5 rounded bg-[#EFE6D5] text-[#6B5848] border border-[#CBB697]">
                  {list.length} người
                </span>
              </div>
              <div className="space-y-2">
                {list.map((c) => (
                  <div
                    key={c.id}
                    className="flex items-center justify-between gap-2 p-2.5 rounded-lg bg-[#FAF5EB] border border-[#E6DAC6]"
                  >
                    <div className="flex items-center gap-2.5 min-w-0">
                      <Avatar name={c.aliasName} username={c.username ?? undefined} size="sm" />
                      <div className="min-w-0">
                        <p className="text-xs font-semibold text-[#2C1E16] truncate">{c.aliasName}</p>
                        <p className="text-[11px] text-[#6B5848] truncate font-mono-code">
                          {c.username ? `@${c.username} · ` : ''}
                          {c.email}
                        </p>
                      </div>
                    </div>
                    <div className="flex items-center gap-2 shrink-0">
                      <RoleBadge role={c.defaultRole} />
                      <button
                        type="button"
                        onClick={() => setPendingDelete(c)}
                        aria-label={`Xóa ${c.aliasName}`}
                        className="p-1 rounded hover:bg-[#FEE2E2] text-[#9A8674] hover:text-[#B91C1C] cursor-pointer"
                      >
                        <Trash2 className="w-3.5 h-3.5" />
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            </div>
          ))}
        </div>
      )}

      <div className="wood-panel rounded-xl p-5 space-y-3">
        <div className="flex items-center gap-2">
          <Users className="w-4 h-4 text-[#5D4037]" aria-hidden="true" />
          <h2 className="font-bold text-base text-[#2C1E16]">Cộng tác viên gần đây (Tự động gợi ý)</h2>
        </div>
        {recentCollaborators.length === 0 ? (
          <p className="text-xs text-[#6B5848]">Chưa có cộng tác viên nào chung project với bạn.</p>
        ) : (
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3">
            {recentCollaborators.map((m) => (
              <div
                key={m.userId}
                className="flex items-center justify-between p-3 rounded-lg bg-[#EFE6D5]/60 border border-[#CBB697]"
              >
                <div className="flex items-center gap-2.5 min-w-0">
                  <Avatar name={m.fullName} username={m.username} size="sm" />
                  <div className="min-w-0">
                    <p className="text-xs font-semibold text-[#2C1E16] truncate">{m.fullName}</p>
                    <p className="text-[11px] text-[#6B5848] font-mono-code truncate">
                      @{m.username} · {m.sharedProjectCount} project
                    </p>
                  </div>
                </div>
                <button
                  type="button"
                  onClick={() => void handleQuickSave(m)}
                  className="inline-flex items-center gap-1 px-2 py-1 rounded bg-[#FFFDF8] hover:bg-[#FEF3C7] border border-[#CBB697] text-[11px] font-semibold text-[#2C1E16] cursor-pointer"
                >
                  <Plus className="w-3 h-3" aria-hidden="true" />
                  Lưu
                </button>
              </div>
            ))}
          </div>
        )}
      </div>

      <WoodyModal
        open={addOpen}
        onClose={() => {
          setAddOpen(false)
          setFormErrors({})
        }}
        title="Thêm liên hệ vào Danh bạ"
        subtitle="Lưu thông tin để mời nhanh vào các Project sau này"
      >
        <form onSubmit={(e) => void handleAdd(e)} noValidate className="space-y-4">
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label htmlFor="cnt-alias" className="block text-xs font-semibold text-[#2C1E16] mb-1">
                Tên gợi nhớ
              </label>
              <input
                id="cnt-alias"
                type="text"
                maxLength={120}
                value={aliasName}
                onChange={(e) => setAliasName(e.target.value)}
                placeholder="VD: Minh Anh (FE)"
                aria-invalid={Boolean(formErrors.aliasName)}
                className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm focus:outline-none focus:border-[#D97706]"
              />
              {formErrors.aliasName && (
                <p role="alert" className="text-[11px] text-[#B91C1C] mt-1">
                  {formErrors.aliasName}
                </p>
              )}
            </div>
            <div>
              <label htmlFor="cnt-username" className="block text-xs font-semibold text-[#2C1E16] mb-1">
                @username (nếu có)
              </label>
              <input
                id="cnt-username"
                type="text"
                maxLength={31}
                value={username}
                onChange={(e) => setUsername(e.target.value)}
                placeholder="minhanh"
                aria-invalid={Boolean(formErrors.username)}
                className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm font-mono-code focus:outline-none focus:border-[#D97706]"
              />
              {formErrors.username && (
                <p role="alert" className="text-[11px] text-[#B91C1C] mt-1">
                  {formErrors.username}
                </p>
              )}
            </div>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            <div className="sm:col-span-2">
              <label htmlFor="cnt-email" className="block text-xs font-semibold text-[#2C1E16] mb-1">
                Email
              </label>
              <input
                id="cnt-email"
                type="email"
                maxLength={255}
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="anh.nm@kancrew.vn"
                aria-invalid={Boolean(formErrors.email)}
                className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm focus:outline-none focus:border-[#D97706]"
              />
              {formErrors.email && (
                <p role="alert" className="text-[11px] text-[#B91C1C] mt-1">
                  {formErrors.email}
                </p>
              )}
            </div>
            <div>
              <label htmlFor="cnt-role" className="block text-xs font-semibold text-[#2C1E16] mb-1">
                Vai trò mặc định
              </label>
              <select
                id="cnt-role"
                value={defaultRole}
                onChange={(e) => setDefaultRole(e.target.value as ProjectRole)}
                className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm focus:outline-none focus:border-[#D97706]"
              >
                <option value="MEMBER">MEMBER</option>
                <option value="VIEWER">VIEWER</option>
                <option value="OWNER">OWNER</option>
              </select>
            </div>
          </div>

          <div>
            <label htmlFor="cnt-group" className="block text-xs font-semibold text-[#2C1E16] mb-1">
              Nhóm mẫu (Crew Preset)
            </label>
            <input
              id="cnt-group"
              type="text"
              maxLength={80}
              value={groupName}
              onChange={(e) => setGroupName(e.target.value)}
              placeholder="Core Dev Crew"
              className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm focus:outline-none focus:border-[#D97706]"
            />
          </div>

          <div className="flex justify-end gap-2">
            <WoodyButton type="button" variant="secondary" onClick={() => setAddOpen(false)}>
              Hủy
            </WoodyButton>
            <WoodyButton type="submit" variant="primary" disabled={submitting}>
              {submitting ? 'Đang lưu...' : 'Lưu liên hệ'}
            </WoodyButton>
          </div>
        </form>
      </WoodyModal>

      <WoodyModal
        open={Boolean(pendingDelete)}
        onClose={() => setPendingDelete(null)}
        title="Xác nhận xóa liên hệ"
        subtitle={pendingDelete ? `Xóa "${pendingDelete.aliasName}" khỏi danh bạ cá nhân?` : undefined}
      >
        <div className="flex justify-end gap-2 pt-2">
          <WoodyButton type="button" variant="secondary" onClick={() => setPendingDelete(null)}>
            Hủy
          </WoodyButton>
          <WoodyButton type="button" variant="danger" onClick={() => void handleConfirmDelete()}>
            Xóa liên hệ
          </WoodyButton>
        </div>
      </WoodyModal>
    </div>
  )
}
