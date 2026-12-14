import { useState } from 'react'
import { Activity, Ban, CheckCircle2, FolderKanban, Power, ShieldAlert, Sparkles, Users } from 'lucide-react'
import { useDispatch, useSelector } from 'react-redux'
import type { RootState } from '../../store'
import { toggleGlobalKillSwitch, toggleProjectAi, toggleUserStatus } from '../../store/kancrewSlice'
import { RoleBadge, WoodyButton } from '../../components/ui/WoodyPrimitives'

export function AdminDashboardPage() {
  const dispatch = useDispatch()
  const users = useSelector((s: RootState) => s.kancrew.users)
  const projects = useSelector((s: RootState) => s.kancrew.projects)
  const tasks = useSelector((s: RootState) => s.kancrew.tasks)
  const aiLogs = useSelector((s: RootState) => s.kancrew.aiUsageLogs)
  const auditLogs = useSelector((s: RootState) => s.kancrew.securityAuditLogs)
  const globalKillSwitch = useSelector((s: RootState) => s.kancrew.globalAiKillSwitch)

  const [tab, setTab] = useState<'AI' | 'USERS' | 'PROJECTS' | 'AUDIT'>('AI')
  const [userSearch, setUserSearch] = useState('')

  const totalTokens = aiLogs.reduce((acc, l) => acc + l.promptTokens + l.completionTokens, 0)
  const totalCost = aiLogs.reduce((acc, l) => acc + l.estimatedCostUsd, 0)

  const filteredUsers = users.filter(
    (u) =>
      u.username.toLowerCase().includes(userSearch.toLowerCase()) ||
      u.email.toLowerCase().includes(userSearch.toLowerCase()),
  )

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

        <WoodyButton
          variant={globalKillSwitch ? 'secondary' : 'danger'}
          onClick={() => dispatch(toggleGlobalKillSwitch())}
        >
          <Power className="w-4 h-4" aria-hidden="true" />
          {globalKillSwitch ? 'Tắt AI Kill-Switch (Khôi phục AI)' : 'Bật AI Kill-Switch Khẩn Cấp'}
        </WoodyButton>
      </div>

      {/* Overview KPIs */}
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
        {[
          { label: 'Tổng Người dùng', value: users.length, sub: 'DAU/MAU: 5 / 6', icon: Users },
          { label: 'Tổng Project', value: projects.length, sub: 'Metadata Oversight', icon: FolderKanban },
          { label: 'Tổng Task hệ thống', value: tasks.length, sub: 'Aggregate count', icon: Activity },
          {
            label: 'AI Tokens & Chi phí',
            value: totalTokens.toLocaleString(),
            sub: `$${totalCost.toFixed(5)} USD`,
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
        <div className="wood-panel rounded-xl overflow-hidden">
          <div className="px-5 py-3 bg-[#EFE6D5] border-b border-[#CBB697] flex items-center justify-between">
            <h2 className="text-sm font-bold text-[#2C1E16]">AI Usage &amp; Reliability Logs</h2>
            <span className="text-xs text-[#6B5848]">Timeout chuẩn: 25s · Max Retry: 2</span>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="bg-[#FAF5EB] border-b border-[#E6DAC6] text-[#6B5848]">
                <tr>
                  <th className="p-3">Project</th>
                  <th className="p-3">User</th>
                  <th className="p-3">Feature</th>
                  <th className="p-3">Tokens</th>
                  <th className="p-3">Latency</th>
                  <th className="p-3">Status</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[#E6DAC6]">
                {aiLogs.map((log) => (
                  <tr key={log.id}>
                    <td className="p-3 font-medium text-[#2C1E16]">{log.projectName}</td>
                    <td className="p-3 font-mono-code">@{log.username}</td>
                    <td className="p-3 font-mono-code">{log.feature}</td>
                    <td className="p-3 font-mono-code">
                      {(log.promptTokens + log.completionTokens).toLocaleString()}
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
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {tab === 'USERS' && (
        <div className="wood-panel rounded-xl overflow-hidden">
          <div className="p-4 bg-[#EFE6D5] border-b border-[#CBB697] flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <h2 className="text-sm font-bold text-[#2C1E16]">Quản lý tài khoản ({filteredUsers.length})</h2>
            <input
              type="text"
              value={userSearch}
              onChange={(e) => setUserSearch(e.target.value)}
              placeholder="Tìm theo @username hoặc email..."
              className="px-3 py-1.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs w-full sm:w-64"
            />
          </div>
          <div className="divide-y divide-[#E6DAC6]">
            {filteredUsers.map((u) => (
              <div key={u.id} className="p-4 flex items-center justify-between gap-3">
                <div>
                  <div className="flex items-center gap-2">
                    <span className="font-semibold text-sm text-[#2C1E16]">{u.fullName}</span>
                    <RoleBadge role={u.systemRole} />
                  </div>
                  <p className="text-xs font-mono-code text-[#6B5848]">
                    @{u.username} · {u.email}
                  </p>
                </div>
                <div className="flex items-center gap-2">
                  <span
                    className={`text-xs font-semibold px-2 py-0.5 rounded ${
                      u.status === 'ACTIVE'
                        ? 'bg-[#ECFCCB] text-[#3F6212]'
                        : 'bg-[#FEE2E2] text-[#B91C1C]'
                    }`}
                  >
                    {u.status}
                  </span>
                  {u.systemRole !== 'SYSTEM_ADMIN' && (
                    <WoodyButton
                      size="sm"
                      variant={u.status === 'ACTIVE' ? 'danger' : 'secondary'}
                      onClick={() => dispatch(toggleUserStatus(u.id))}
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
                  )}
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      {tab === 'PROJECTS' && (
        <div className="wood-panel rounded-xl overflow-hidden">
          <div className="px-5 py-3 bg-[#EFE6D5] border-b border-[#CBB697] flex items-center justify-between">
            <h2 className="text-sm font-bold text-[#2C1E16]">Project Oversight (Chỉ hiển thị Metadata)</h2>
            <span className="text-[11px] text-[#6B5848]">Privacy Guard: Không truy cập nội dung Task</span>
          </div>
          <div className="divide-y divide-[#E6DAC6]">
            {projects.map((p) => (
              <div key={p.id} className="p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                <div>
                  <div className="flex items-center gap-2">
                    <span className="font-mono-code text-xs font-bold px-1.5 py-0.5 rounded bg-[#EFE6D5] border border-[#CBB697]">
                      {p.keyPrefix}
                    </span>
                    <span className="font-semibold text-sm text-[#2C1E16]">{p.name}</span>
                  </div>
                  <p className="text-xs text-[#6B5848] mt-1 font-mono-code">
                    Members: {p.memberCount} · Tasks: {p.taskCount} · AI Quota:{' '}
                    {p.aiTokensUsedThisMonth.toLocaleString()}/{p.aiMonthlyQuota.toLocaleString()}
                  </p>
                </div>
                <WoodyButton
                  size="sm"
                  variant={p.aiEnabled ? 'secondary' : 'primary'}
                  onClick={() => dispatch(toggleProjectAi(p.id))}
                >
                  {p.aiEnabled ? 'Tắt AI Project' : 'Bật AI Project'}
                </WoodyButton>
              </div>
            ))}
          </div>
        </div>
      )}

      {tab === 'AUDIT' && (
        <div className="wood-panel rounded-xl overflow-hidden">
          <div className="px-5 py-3 bg-[#EFE6D5] border-b border-[#CBB697]">
            <h2 className="text-sm font-bold text-[#2C1E16]">Security Audit Log (Append-Only)</h2>
          </div>
          <div className="divide-y divide-[#E6DAC6]">
            {auditLogs.map((a) => (
              <div key={a.id} className="p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-2 text-xs">
                <div>
                  <span className="font-mono-code font-bold text-[#2C1E16]">{a.action}</span>
                  <span className="text-[#6B5848]">
                    {' '}
                    bởi <span className="font-mono-code font-semibold">@{a.actorUsername}</span> —{' '}
                    {a.metadataSummary}
                  </span>
                </div>
                <span className="font-mono-code text-[11px] text-[#9A8674]">
                  IP: {a.ipAddress} · {new Date(a.createdAt).toLocaleString('vi-VN')}
                </span>
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  )
}
