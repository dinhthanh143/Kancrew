import React, { useMemo, useState } from 'react'
import { Layers, Plus, Trash2, UserPlus, Users } from 'lucide-react'
import { useDispatch, useSelector } from 'react-redux'
import type { RootState } from '../../store'
import { addContact, removeContact } from '../../store/kancrewSlice'
import type { ProjectRole } from '../../types/kancrew'
import { Avatar, RoleBadge, WoodyButton, WoodyModal } from '../../components/ui/WoodyPrimitives'
import { EmptyState } from '../../components/ui/LoadingAndEmpty'
import { useToast } from '../../components/ui/toastContext'

export function ContactsPage() {
  const dispatch = useDispatch()
  const toast = useToast()
  const user = useSelector((s: RootState) => s.auth.user)
  const contacts = useSelector((s: RootState) => s.kancrew.contacts)
  const members = useSelector((s: RootState) => s.kancrew.members)

  const [addOpen, setAddOpen] = useState(false)
  const [aliasName, setAliasName] = useState('')
  const [username, setUsername] = useState('')
  const [email, setEmail] = useState('')
  const [defaultRole, setDefaultRole] = useState<ProjectRole>('MEMBER')
  const [groupName, setGroupName] = useState('Core Dev Crew')

  const crewGroups = useMemo(() => {
    const map = new Map<string, typeof contacts>()
    contacts.forEach((c) => {
      const g = c.groupName || 'Chưa phân nhóm'
      map.set(g, [...(map.get(g) ?? []), c])
    })
    return Array.from(map.entries())
  }, [contacts])

  const handleAdd = (e: React.FormEvent) => {
    e.preventDefault()
    if (!aliasName.trim() || !email.trim()) return
    dispatch(
      addContact({
        ownerUserId: user?.id ?? '11111111-1111-1111-1111-111111111102',
        aliasName: aliasName.trim(),
        email: email.trim(),
        username: username.replace(/^@/, '').trim() || null,
        defaultRole,
        groupName: groupName.trim() || null,
      }),
    )
    setAliasName('')
    setUsername('')
    setEmail('')
    setAddOpen(false)
    toast.success('Đã thêm liên hệ', `${aliasName.trim()} đã được lưu vào danh bạ của bạn.`)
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

      {/* Crew Presets */}
      {crewGroups.length === 0 ? (
        <EmptyState
          icon={Users}
          title="Danh bạ cá nhân đang trống"
          description="Lưu lại @username và email của đồng đội vào từng Crew Preset để mời cả nhóm vào Project chỉ với 1 click."
          action={
            <WoodyButton variant="primary" onClick={() => setAddOpen(true)}>
              <UserPlus className="w-4 h-4" aria-hidden={true} />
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
                      onClick={() => dispatch(removeContact(c.id))}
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

      {/* Recent Collaborators */}
      <div className="wood-panel rounded-xl p-5 space-y-3">
        <div className="flex items-center gap-2">
          <Users className="w-4 h-4 text-[#5D4037]" aria-hidden="true" />
          <h2 className="font-bold text-base text-[#2C1E16]">Cộng tác viên gần đây (Tự động gợi ý)</h2>
        </div>
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3">
          {members.map((m) => (
            <div
              key={m.id}
              className="flex items-center justify-between p-3 rounded-lg bg-[#EFE6D5]/60 border border-[#CBB697]"
            >
              <div className="flex items-center gap-2.5 min-w-0">
                <Avatar name={m.fullName} username={m.username} size="sm" />
                <div className="min-w-0">
                  <p className="text-xs font-semibold text-[#2C1E16] truncate">{m.fullName}</p>
                  <p className="text-[11px] text-[#6B5848] font-mono-code truncate">@{m.username}</p>
                </div>
              </div>
              <button
                type="button"
                onClick={() =>
                  dispatch(
                    addContact({
                      ownerUserId: user?.id ?? '11111111-1111-1111-1111-111111111102',
                      contactUserId: m.userId,
                      aliasName: m.fullName,
                      email: m.email,
                      username: m.username,
                      defaultRole: 'MEMBER',
                      groupName: 'Core Dev Crew',
                    }),
                  )
                }
                className="inline-flex items-center gap-1 px-2 py-1 rounded bg-[#FFFDF8] hover:bg-[#FEF3C7] border border-[#CBB697] text-[11px] font-semibold text-[#2C1E16] cursor-pointer"
              >
                <Plus className="w-3 h-3" aria-hidden="true" />
                Lưu
              </button>
            </div>
          ))}
        </div>
      </div>

      <WoodyModal
        open={addOpen}
        onClose={() => setAddOpen(false)}
        title="Thêm liên hệ vào Danh bạ"
        subtitle="Lưu thông tin để mời nhanh vào các Project sau này"
      >
        <form onSubmit={handleAdd} className="space-y-4">
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label htmlFor="cnt-alias" className="block text-xs font-semibold text-[#2C1E16] mb-1">
                Tên gợi nhớ
              </label>
              <input
                id="cnt-alias"
                type="text"
                required
                value={aliasName}
                onChange={(e) => setAliasName(e.target.value)}
                placeholder="VD: Minh Anh (FE)"
                className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm focus:outline-none focus:border-[#D97706]"
              />
            </div>
            <div>
              <label htmlFor="cnt-username" className="block text-xs font-semibold text-[#2C1E16] mb-1">
                @username (nếu có)
              </label>
              <input
                id="cnt-username"
                type="text"
                value={username}
                onChange={(e) => setUsername(e.target.value)}
                placeholder="minhanh"
                className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm font-mono-code focus:outline-none focus:border-[#D97706]"
              />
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
                required
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="anh.nm@kancrew.vn"
                className="w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm focus:outline-none focus:border-[#D97706]"
              />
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
            <WoodyButton type="submit" variant="primary">
              Lưu liên hệ
            </WoodyButton>
          </div>
        </form>
      </WoodyModal>
    </div>
  )
}
