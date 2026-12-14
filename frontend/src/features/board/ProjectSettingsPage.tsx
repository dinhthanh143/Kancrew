import React, { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { ArrowLeft, Bell, Lock, Plus, Send, ShieldCheck, Sparkles, UserPlus, Webhook } from 'lucide-react'
import { useDispatch, useSelector } from 'react-redux'
import type { RootState } from '../../store'
import { addWebhook, updateMemberRole } from '../../store/kancrewSlice'
import type { ProjectRole, WebhookEvent, WebhookProvider } from '../../types/kancrew'
import { Avatar, RoleBadge, WoodyButton } from '../../components/ui/WoodyPrimitives'

export function ProjectSettingsPage() {
  const { projectId } = useParams<{ projectId: string }>()
  const dispatch = useDispatch()
  const project = useSelector((s: RootState) => s.kancrew.projects.find((p) => p.id === projectId))
  const members = useSelector((s: RootState) =>
    s.kancrew.members.filter((m) => m.projectId === projectId),
  )
  const contacts = useSelector((s: RootState) => s.kancrew.contacts)
  const webhooks = useSelector((s: RootState) =>
    s.kancrew.webhooks.filter((w) => w.projectId === projectId),
  )

  const [tab, setTab] = useState<'MEMBERS' | 'WEBHOOKS' | 'AI'>('MEMBERS')
  const [inviteQuery, setInviteQuery] = useState('')
  const [inviteRole, setInviteRole] = useState<ProjectRole>('MEMBER')
  const [inviteSentMsg, setInviteSentMsg] = useState('')

  const [whName, setWhName] = useState('')
  const [whProvider, setWhProvider] = useState<WebhookProvider>('ZALO_BOT')
  const [whUrl, setWhUrl] = useState('')
  const [testResult, setTestResult] = useState<string | null>(null)

  if (!project) {
    return <div className="p-8 text-sm text-[#6B5848]">Không tìm thấy Project.</div>
  }

  const ownerCount = members.filter((m) => m.role === 'OWNER').length

  const handleInviteSubmit = (e: React.FormEvent) => {
    e.preventDefault()
    if (!inviteQuery.trim()) return
    setInviteSentMsg(`Đã gửi lời mời tới ${inviteQuery} với vai trò ${inviteRole}.`)
    setInviteQuery('')
  }

  const handleCrewPresetInvite = (groupName: string) => {
    const groupMembers = contacts.filter((c) => c.groupName === groupName)
    setInviteSentMsg(
      `Đã gửi lời mời 1-click tới ${groupMembers.length} thành viên thuộc nhóm "${groupName}".`,
    )
  }

  const handleAddWebhook = (e: React.FormEvent) => {
    e.preventDefault()
    if (!whName.trim() || !whUrl.trim()) return
    dispatch(
      addWebhook({
        projectId: project.id,
        name: whName.trim(),
        provider: whProvider,
        webhookUrl: whUrl.trim(),
        events: ['TASK_BLOCKED', 'TASK_OVERDUE', 'WEEKLY_REPORT_READY'] as WebhookEvent[],
        isActive: true,
      }),
    )
    setWhName('')
    setWhUrl('')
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
            <form onSubmit={handleInviteSubmit} className="flex flex-col sm:flex-row gap-2.5">
              <input
                type="text"
                value={inviteQuery}
                onChange={(e) => setInviteQuery(e.target.value)}
                placeholder="Nhập chính xác @username hoặc email..."
                className="flex-1 px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm"
              />
              <select
                value={inviteRole}
                onChange={(e) => setInviteRole(e.target.value as ProjectRole)}
                className="px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm"
              >
                <option value="MEMBER">MEMBER</option>
                <option value="VIEWER">VIEWER</option>
                <option value="OWNER">OWNER</option>
              </select>
              <WoodyButton type="submit" variant="primary">
                Gửi lời mời
              </WoodyButton>
            </form>

            {/* 1-click Crew Preset Invite */}
            <div className="pt-3 border-t border-[#E6DAC6] flex flex-wrap items-center gap-2">
              <span className="text-xs font-semibold text-[#6B5848]">Mời nhanh theo Crew Preset:</span>
              {['Core Dev Crew', 'QA & Review'].map((grp) => (
                <WoodyButton
                  key={grp}
                  type="button"
                  size="sm"
                  variant="secondary"
                  onClick={() => handleCrewPresetInvite(grp)}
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
                        onChange={(e) =>
                          dispatch(
                            updateMemberRole({
                              memberId: m.id,
                              role: e.target.value as ProjectRole,
                            }),
                          )
                        }
                        className="px-2 py-1 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs disabled:opacity-50"
                      >
                        <option value="OWNER">OWNER</option>
                        <option value="MEMBER">MEMBER</option>
                        <option value="VIEWER">VIEWER</option>
                      </select>
                      {isLastOwner && (
                        <span title="Không thể hạ quyền Owner cuối cùng">
                          <Lock className="w-3.5 h-3.5 text-[#9A8674]" aria-hidden="true" />
                        </span>
                      )}
                    </div>
                  </div>
                )
              })}
            </div>
          </div>
        </div>
      )}

      {tab === 'WEBHOOKS' && (
        <div className="space-y-5">
          <div className="wood-panel rounded-xl p-5 space-y-4">
            <h2 className="text-sm font-bold text-[#2C1E16] flex items-center gap-2">
              <Webhook className="w-4 h-4 text-[#D97706]" aria-hidden="true" />
              Cấu hình Outgoing Webhook (Zalo Bot / Zalo OA / n8n)
            </h2>

            <div className="space-y-2.5">
              {webhooks.map((w) => (
                <div
                  key={w.id}
                  className="p-3.5 rounded-xl bg-[#FAF5EB] border border-[#E6DAC6] flex flex-col sm:flex-row sm:items-center justify-between gap-3"
                >
                  <div>
                    <div className="flex items-center gap-2">
                      <span className="font-bold text-sm text-[#2C1E16]">{w.name}</span>
                      <span className="font-mono-code text-[10px] px-1.5 py-0.5 rounded bg-[#EFE6D5] border border-[#CBB697]">
                        {w.provider}
                      </span>
                    </div>
                    <p className="text-xs font-mono-code text-[#6B5848] mt-0.5">{w.webhookUrl}</p>
                    <p className="text-[11px] text-[#6B5848] mt-1">
                      Sự kiện: {w.events.join(', ')}
                    </p>
                  </div>
                  <WoodyButton
                    size="sm"
                    variant="secondary"
                    onClick={() =>
                      setTestResult(
                        `200 OK — Đã gửi JSON payload mẫu tới ${w.name} (${w.provider})`,
                      )
                    }
                  >
                    <Send className="w-3.5 h-3.5" aria-hidden="true" />
                    Test Webhook
                  </WoodyButton>
                </div>
              ))}
            </div>

            {testResult && (
              <div className="p-3 rounded-lg bg-[#ECFCCB] border border-[#84CC16] text-xs font-mono-code text-[#3F6212]">
                {testResult}
              </div>
            )}

            <form onSubmit={handleAddWebhook} className="grid grid-cols-1 sm:grid-cols-4 gap-2.5 pt-3 border-t border-[#E6DAC6]">
              <input
                type="text"
                required
                value={whName}
                onChange={(e) => setWhName(e.target.value)}
                placeholder="Tên kênh (VD: Zalo PM)"
                className="px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs"
              />
              <select
                value={whProvider}
                onChange={(e) => setWhProvider(e.target.value as WebhookProvider)}
                className="px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs"
              >
                <option value="ZALO_BOT">ZALO_BOT</option>
                <option value="ZALO_OA">ZALO_OA</option>
                <option value="N8N">N8N</option>
                <option value="GENERIC">GENERIC</option>
              </select>
              <input
                type="url"
                required
                value={whUrl}
                onChange={(e) => setWhUrl(e.target.value)}
                placeholder="https://..."
                className="px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs"
              />
              <WoodyButton type="submit" variant="primary" size="sm">
                Thêm Webhook
              </WoodyButton>
            </form>
          </div>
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
